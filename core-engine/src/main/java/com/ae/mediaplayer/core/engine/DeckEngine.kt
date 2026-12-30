package com.ae.mediaplayer.core.engine

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.ae.mediaplayer.core.engine.audio.AeEqualizerController
import com.ae.mediaplayer.core.engine.mixer.MixerMath
import com.ae.mediaplayer.core.engine.model.AbLoopState
import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.engine.model.EqualizerState
import com.ae.mediaplayer.core.engine.model.MasterMixerState
import com.ae.mediaplayer.core.engine.model.TrackOption
import com.ae.mediaplayer.core.engine.model.TransitionState
import com.ae.mediaplayer.core.library.db.PlaybackHistoryDao
import com.ae.mediaplayer.core.library.db.PlaybackHistoryEntity
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.library.preferences.AePreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-deck playback engine built on AndroidX Media3 (ExoPlayer).
 * - Owns up to 4 isolated deck slots ([DeckId.DECK_1]..[DeckId.DECK_4]) that can play audio AND video
 *   simultaneously with independent volume, mute, loop, speed/pitch, and crossfader assignment.
 * - Uses equal-power crossfading ([MixerMath]) and master gain for smooth DJ mixing.
 * - Only [DeckId.DECK_1] claims Android AudioFocus so secondary decks mix seamlessly without interrupting each other.
 * - Supports seamless video <-> audio switching per deck by toggling TRACK_TYPE_VIDEO without reloading media.
 */
@UnstableApi
@Singleton
class DeckEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val historyDao: PlaybackHistoryDao,
    private val preferencesRepo: AePreferencesRepository,
    private val equalizerController: AeEqualizerController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val players = ConcurrentHashMap<DeckId, ExoPlayer>()
    private val deckStates = ConcurrentHashMap<DeckId, MutableStateFlow<DeckState>>()
    private val deckQueues = ConcurrentHashMap<DeckId, List<AeMediaItem>>()
    private val deckExternalSubs = ConcurrentHashMap<DeckId, List<MediaItem.SubtitleConfiguration>>()

    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var transitionJob: Job? = null
    private var lastSavedPositionMs: Long = -1L

    val equalizerState: StateFlow<EqualizerState> = equalizerController.state

    private val _masterState = MutableStateFlow(MasterMixerState())
    val masterState: StateFlow<MasterMixerState> = _masterState.asStateFlow()

    private val _primaryDeckState: MutableStateFlow<DeckState> = getOrCreateStateFlow(DeckId.DECK_1)
    val primaryDeckState: StateFlow<DeckState> = _primaryDeckState.asStateFlow()

    fun getDeckState(deckId: DeckId): StateFlow<DeckState> = getOrCreateStateFlow(deckId).asStateFlow()

    private fun getOrCreateStateFlow(deckId: DeckId): MutableStateFlow<DeckState> =
        deckStates.getOrPut(deckId) { MutableStateFlow(DeckState(deckId = deckId)) }

    /**
     * Returns the live [ExoPlayer] for [deckId], creating it lazily on first access.
     */
    fun getOrCreatePlayer(deckId: DeckId = DeckId.DECK_1): ExoPlayer {
        players[deckId]?.let { return it }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // Leaner buffers for secondary decks keep memory/CPU low when all 4 decks play simultaneously.
        val isPrimary = (deckId == DeckId.DECK_1)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ if (isPrimary) 15_000 else 8_000,
                /* maxBufferMs = */ if (isPrimary) 50_000 else 20_000,
                /* bufferForPlaybackMs = */ if (isPrimary) 1_200 else 800,
                /* bufferForPlaybackAfterRebufferMs = */ if (isPrimary) 2_500 else 1_500
            )
            .build()

        val player = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, isPrimary)
            .setHandleAudioBecomingNoisy(isPrimary)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .build()

        player.addListener(createPlayerListener(deckId, player))
        players[deckId] = player
        applyEffectiveGain(deckId)

        if (isPrimary) {
            attachSavedPreferences(player)
        }
        if (tickerJob?.isActive != true) {
            startPositionTicker()
        }
        return player
    }

    private fun attachSavedPreferences(player: ExoPlayer) {
        scope.launch {
            val prefs = preferencesRepo.preferences.first()
            player.setPlaybackSpeed(prefs.defaultPlaybackSpeed.coerceIn(0.25f, 4.0f))
            getOrCreateStateFlow(DeckId.DECK_1).update { it.copy(playbackSpeed = prefs.defaultPlaybackSpeed) }
            if (player.audioSessionId != 0) {
                equalizerController.attachToAudioSession(
                    audioSessionId = player.audioSessionId,
                    initialEnabled = prefs.equalizerEnabled,
                    initialPreset = prefs.equalizerPresetIndex,
                    initialLevels = prefs.equalizerBandLevels
                )
            }
        }
    }

    private fun createPlayerListener(deckId: DeckId, player: ExoPlayer): Player.Listener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                getOrCreateStateFlow(deckId).update { it.copy(isPlaying = isPlaying, errorMessage = null) }
                if (!isPlaying && deckId == DeckId.DECK_1) {
                    persistCurrentPosition()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                getOrCreateStateFlow(deckId).update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = player.duration.coerceAtLeast(0L)
                    )
                }
                if (playbackState == Player.STATE_READY && deckId == DeckId.DECK_1) {
                    scope.launch {
                        val prefs = preferencesRepo.preferences.first()
                        equalizerController.attachToAudioSession(
                            audioSessionId = player.audioSessionId,
                            initialEnabled = prefs.equalizerEnabled,
                            initialPreset = prefs.equalizerPresetIndex,
                            initialLevels = prefs.equalizerBandLevels
                        )
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                val queue = deckQueues[deckId].orEmpty()
                val item = queue.getOrNull(index)
                getOrCreateStateFlow(deckId).update {
                    it.copy(
                        currentItem = item ?: it.currentItem,
                        currentIndex = index,
                        abLoop = AbLoopState(),
                        errorMessage = null
                    )
                }
                if (item != null && deckId == DeckId.DECK_1) {
                    recordHistoryStart(item)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                updateTracksState(deckId, tracks)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                getOrCreateStateFlow(deckId).update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                getOrCreateStateFlow(deckId).update { it.copy(playbackSpeed = playbackParameters.speed) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                getOrCreateStateFlow(deckId).update {
                    it.copy(repeatMode = repeatMode, isLooping = repeatMode == Player.REPEAT_MODE_ONE)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                getOrCreateStateFlow(deckId).update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onPlayerError(error: PlaybackException) {
                getOrCreateStateFlow(deckId).update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
                    )
                }
            }
        }

    fun playQueue(
        items: List<AeMediaItem>,
        startIndex: Int = 0,
        audioOnly: Boolean = false,
        deckId: DeckId = DeckId.DECK_1
    ) {
        if (items.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        val player = getOrCreatePlayer(deckId)
        deckQueues[deckId] = items
        deckExternalSubs.remove(deckId)

        val targetItem = items[safeIndex]
        val mediaItems = items.map { toMedia3Item(it) }

        scope.launch {
            val prefs = preferencesRepo.preferences.first()
            val resumeMs = if (deckId == DeckId.DECK_1 && prefs.resumeLastPosition && targetItem.type == AeMediaType.VIDEO && !targetItem.isNetworkStream) {
                val hist = historyDao.getByUri(targetItem.uriString)
                if (hist != null && hist.durationMs > 30_000L && hist.lastPositionMs in 5_000L..(hist.durationMs - 10_000L)) {
                    hist.lastPositionMs
                } else 0L
            } else 0L

            setAudioOnlyMode(audioOnly || targetItem.type == AeMediaType.AUDIO, deckId)
            player.setMediaItems(mediaItems, safeIndex, resumeMs)
            player.prepare()
            player.playWhenReady = true
            applyEffectiveGain(deckId)

            getOrCreateStateFlow(deckId).update {
                it.copy(
                    currentItem = targetItem,
                    queue = items,
                    currentIndex = safeIndex,
                    isAudioOnlyMode = audioOnly || targetItem.type == AeMediaType.AUDIO,
                    abLoop = AbLoopState(),
                    errorMessage = null
                )
            }
            if (deckId == DeckId.DECK_1) {
                recordHistoryStart(targetItem)
            }
        }
    }

    fun playSingle(item: AeMediaItem, audioOnly: Boolean = false, deckId: DeckId = DeckId.DECK_1) {
        playQueue(listOf(item), startIndex = 0, audioOnly = audioOnly, deckId = deckId)
    }

    fun unloadDeck(deckId: DeckId) {
        if (deckId == DeckId.DECK_1) {
            players[deckId]?.stop()
            players[deckId]?.clearMediaItems()
            deckQueues.remove(deckId)
            deckExternalSubs.remove(deckId)
            getOrCreateStateFlow(deckId).update {
                DeckState(deckId = deckId, crossfaderSide = it.crossfaderSide)
            }
            return
        }
        players.remove(deckId)?.release()
        deckQueues.remove(deckId)
        deckExternalSubs.remove(deckId)
        getOrCreateStateFlow(deckId).update {
            DeckState(deckId = deckId, crossfaderSide = deckId.defaultSide)
        }
    }

    /**
     * Seamlessly toggles Video <-> Audio mode by disabling/enabling the video renderer track.
     * No reload, no buffering hiccup, zero position jump. Also frees hardware video decoders
     * when running multiple simultaneous decks!
     */
    fun setAudioOnlyMode(audioOnly: Boolean, deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .build()
        getOrCreateStateFlow(deckId).update { it.copy(isAudioOnlyMode = audioOnly) }
    }

    fun toggleAudioOnlyMode(deckId: DeckId = DeckId.DECK_1): Boolean {
        val next = !getOrCreateStateFlow(deckId).value.isAudioOnlyMode
        setAudioOnlyMode(next, deckId)
        return next
    }

    fun togglePlayPause(deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        if (player.isPlaying) player.pause() else player.play()
    }

    fun play(deckId: DeckId = DeckId.DECK_1) = getOrCreatePlayer(deckId).play()

    fun pause(deckId: DeckId = DeckId.DECK_1) = getOrCreatePlayer(deckId).pause()

    /**
     * Completely stops playback on [deckId], clears its queue/notification session,
     * and cancels any active transition or sleep timer (for primary deck).
     */
    fun stopAndClear(deckId: DeckId = DeckId.DECK_1) {
        if (deckId == DeckId.DECK_1) {
            persistCurrentPosition()
            sleepTimerJob?.cancel()
            transitionJob?.cancel()
            _masterState.update { it.copy(transition = TransitionState()) }
        }
        players[deckId]?.let { player ->
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
        }
        deckQueues.remove(deckId)
        deckExternalSubs.remove(deckId)
        getOrCreateStateFlow(deckId).update {
            DeckState(deckId = deckId, crossfaderSide = it.crossfaderSide)
        }
    }

    fun playAllLoadedDecks() {
        players.forEach { (deckId, player) ->
            if (getOrCreateStateFlow(deckId).value.currentItem != null) {
                player.play()
            }
        }
    }

    fun pauseAllDecks() {
        players.values.forEach { it.pause() }
    }

    fun syncAllDeckSpeeds(targetSpeed: Float) {
        val clamped = targetSpeed.coerceIn(0.25f, 4.0f)
        players.keys.forEach { deckId ->
            players[deckId]?.setPlaybackSpeed(clamped)
            getOrCreateStateFlow(deckId).update { it.copy(playbackSpeed = clamped) }
        }
    }

    fun seekTo(positionMs: Long, deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        val dur = player.duration.coerceAtLeast(0L)
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        player.seekTo(target)
        getOrCreateStateFlow(deckId).update { it.copy(positionMs = target) }
    }

    fun seekBy(deltaMs: Long, deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        seekTo(player.currentPosition + deltaMs, deckId)
    }

    fun nudgeDeck(deltaMs: Long, deckId: DeckId) {
        seekBy(deltaMs, deckId)
    }

    fun skipNext(deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
    }

    fun skipPrevious(deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        if (player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        }
    }

    fun setPlaybackSpeed(speed: Float, deckId: DeckId = DeckId.DECK_1) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        getOrCreatePlayer(deckId).setPlaybackSpeed(clamped)
        getOrCreateStateFlow(deckId).update { it.copy(playbackSpeed = clamped) }
        if (deckId == DeckId.DECK_1) {
            scope.launch { preferencesRepo.setDefaultSpeed(clamped) }
        }
    }

    // --- Mixer / Gain / Crossfader ---
    fun setVolume(volume: Float, deckId: DeckId = DeckId.DECK_1) {
        val clamped = volume.coerceIn(0f, 1f)
        getOrCreateStateFlow(deckId).update { it.copy(volume = clamped, isMuted = clamped == 0f) }
        applyEffectiveGain(deckId)
    }

    fun toggleMute(deckId: DeckId = DeckId.DECK_1) {
        getOrCreateStateFlow(deckId).update { it.copy(isMuted = !it.isMuted) }
        applyEffectiveGain(deckId)
    }

    fun setCrossfaderSide(side: CrossfaderSide, deckId: DeckId) {
        getOrCreateStateFlow(deckId).update { it.copy(crossfaderSide = side) }
        applyEffectiveGain(deckId)
    }

    fun setCrossfader(position: Float) {
        val clamped = position.coerceIn(-1f, 1f)
        _masterState.update { it.copy(crossfader = clamped) }
        applyAllGains()
    }

    /**
     * Plays the deck while muted (Cue / silent preview mode) so you can align & prepare it
     * before transitioning into the live mix.
     */
    fun playCueMuted(deckId: DeckId) {
        val player = getOrCreatePlayer(deckId)
        if (getOrCreateStateFlow(deckId).value.currentItem == null) return
        getOrCreateStateFlow(deckId).update { it.copy(isMuted = true) }
        applyEffectiveGain(deckId)
        if (!player.isPlaying) {
            player.play()
        }
    }

    /**
     * Smoothly transitions FROM wherever the mix currently is directly TO [targetDeckId]
     * over [durationSec] (0 = instant cut, 10/20/30s = smooth overlap fade).
     * - Auto-starts & unmutes [targetDeckId] so it plays smoothly right at transition start.
     * - Fades all other active decks down to 0% and pauses them when the fade finishes.
     * - Resets crossfader smoothly to neutral (0f) so the target deck always reaches full gain.
     */
    fun transitionToDeck(
        targetDeckId: DeckId,
        durationSec: Int = _masterState.value.transitionDurationSec
    ) {
        transitionJob?.cancel()
        val safeSec = durationSec.coerceIn(0, 30)
        val targetFlow = getOrCreateStateFlow(targetDeckId)
        val targetPlayer = getOrCreatePlayer(targetDeckId)

        // Snapshot starting transition gains for all 4 decks
        val startGains = DeckId.entries.associateWith { id ->
            val st = getOrCreateStateFlow(id).value
            when {
                id == targetDeckId && !st.isPlaying -> 0f
                st.isMuted -> 0f
                else -> st.transitionGain
            }
        }
        val startCrossfader = _masterState.value.crossfader

        // Ensure target deck is unmuted, playing, and ready to fade in
        targetFlow.update { it.copy(isMuted = false, transitionGain = startGains[targetDeckId] ?: 0f) }
        if (targetFlow.value.currentItem != null && !targetPlayer.isPlaying) {
            targetPlayer.play()
        }

        if (safeSec == 0) {
            DeckId.entries.forEach { id ->
                val isTarget = (id == targetDeckId)
                getOrCreateStateFlow(id).update {
                    it.copy(
                        transitionGain = if (isTarget) 1f else 0f,
                        isMuted = if (isTarget) false else it.isMuted
                    )
                }
                if (!isTarget && players[id]?.isPlaying == true) {
                    players[id]?.pause()
                }
            }
            _masterState.update {
                it.copy(
                    crossfader = 0f,
                    activeFocusDeck = targetDeckId,
                    transition = TransitionState()
                )
            }
            applyAllGains()
            return
        }

        val label = "→ ${targetDeckId.label}"
        val totalMs = safeSec * 1000L
        val stepMs = 40L
        val startTime = System.currentTimeMillis()
        _masterState.update {
            it.copy(
                activeFocusDeck = targetDeckId,
                transition = TransitionState(
                    isActive = true,
                    targetDeckId = targetDeckId,
                    directionLabel = label,
                    durationSec = safeSec,
                    progress = 0f
                )
            )
        }

        transitionJob = scope.launch {
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val fraction = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

                DeckId.entries.forEach { id ->
                    val startG = startGains[id] ?: if (id == targetDeckId) 0f else 1f
                    val endG = if (id == targetDeckId) 1f else 0f
                    val curG = MixerMath.transitionDeckGain(startG, endG, fraction)
                    getOrCreateStateFlow(id).update { it.copy(transitionGain = curG) }
                }

                val cf = MixerMath.smoothTransitionCrossfader(startCrossfader, 0f, fraction)
                _masterState.update {
                    it.copy(
                        crossfader = cf,
                        transition = TransitionState(
                            isActive = fraction < 1f,
                            targetDeckId = targetDeckId,
                            directionLabel = label,
                            durationSec = safeSec,
                            progress = fraction
                        )
                    )
                }
                applyAllGains()
                if (fraction >= 1f) break
                delay(stepMs)
            }

            // Pause outgoing decks cleanly after full overlap fade finishes
            DeckId.entries.forEach { id ->
                if (id != targetDeckId && players[id]?.isPlaying == true) {
                    players[id]?.pause()
                }
            }
            _masterState.update {
                it.copy(
                    crossfader = 0f,
                    activeFocusDeck = targetDeckId,
                    transition = TransitionState()
                )
            }
            applyAllGains()
        }
    }

    fun setTransitionDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 30)
        _masterState.update { it.copy(transitionDurationSec = clamped) }
    }

    fun setTalkoverDucking(ducked: Boolean) {
        _masterState.update { it.copy(talkoverDucked = ducked) }
        applyAllGains()
    }

    fun cancelTransition() {
        transitionJob?.cancel()
        transitionJob = null
        _masterState.update { it.copy(transition = TransitionState()) }
    }

    /**
     * Smooth equal-power crossfade transition with configurable overlap (1..30 seconds).
     * Starts incoming decks immediately so both sides overlap seamlessly, then pauses outgoing decks at 100%.
     */
    fun transitionBetweenSides(toRight: Boolean, durationSec: Int = _masterState.value.transitionDurationSec) {
        transitionJob?.cancel()
        val safeSec = durationSec.coerceIn(1, 30)
        val startPos = _masterState.value.crossfader
        val targetPos = if (toRight) 1f else -1f
        val targetSide = if (toRight) CrossfaderSide.RIGHT else CrossfaderSide.LEFT
        val outgoingSide = if (toRight) CrossfaderSide.LEFT else CrossfaderSide.RIGHT
        val label = if (toRight) "A → B" else "B → A"

        // Ensure incoming loaded decks start playing right at transition start for true overlap
        players.forEach { (deckId, player) ->
            val st = getOrCreateStateFlow(deckId).value
            if (st.currentItem != null && st.crossfaderSide == targetSide && !player.isPlaying) {
                player.play()
            }
        }

        val totalMs = safeSec * 1000L
        val stepMs = 40L
        val startTime = System.currentTimeMillis()
        _masterState.update {
            it.copy(
                transition = TransitionState(
                    isActive = true,
                    directionLabel = label,
                    durationSec = safeSec,
                    progress = 0f
                )
            )
        }

        transitionJob = scope.launch {
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val fraction = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                val cf = MixerMath.smoothTransitionCrossfader(startPos, targetPos, fraction)
                _masterState.update {
                    it.copy(
                        crossfader = cf,
                        transition = TransitionState(
                            isActive = fraction < 1f,
                            directionLabel = label,
                            durationSec = safeSec,
                            progress = fraction
                        )
                    )
                }
                applyAllGains()
                if (fraction >= 1f) break
                delay(stepMs)
            }
            // Pause outgoing decks cleanly after full overlap fade completes
            players.forEach { (deckId, player) ->
                val st = getOrCreateStateFlow(deckId).value
                if (st.crossfaderSide == outgoingSide && player.isPlaying) {
                    player.pause()
                }
            }
            _masterState.update { it.copy(transition = TransitionState()) }
        }
    }

    fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _masterState.update { it.copy(masterVolume = clamped, masterMuted = clamped == 0f) }
        applyAllGains()
    }

    fun toggleMasterMute() {
        _masterState.update { it.copy(masterMuted = !it.masterMuted) }
        applyAllGains()
    }

    private fun applyAllGains() {
        DeckId.entries.forEach { applyEffectiveGain(it) }
    }

    private fun applyEffectiveGain(deckId: DeckId) {
        val master = _masterState.value
        val stateFlow = getOrCreateStateFlow(deckId)
        val deck = stateFlow.value
        val duckMult = if (master.talkoverDucked) 0.35f else 1.0f
        val eff = MixerMath.effectiveVolume(
            deckVolume = deck.volume,
            deckMuted = deck.isMuted,
            crossfader = master.crossfader,
            side = deck.crossfaderSide,
            masterVolume = master.masterVolume,
            masterMuted = master.masterMuted,
            duckMultiplier = duckMult,
            transitionGain = deck.transitionGain
        )
        players[deckId]?.volume = eff
        stateFlow.update { it.copy(effectiveVolume = eff) }
    }

    fun toggleDeckLoop(deckId: DeckId) {
        val player = getOrCreatePlayer(deckId)
        val next = if (player.repeatMode == Player.REPEAT_MODE_ONE) {
            Player.REPEAT_MODE_OFF
        } else {
            Player.REPEAT_MODE_ONE
        }
        player.repeatMode = next
    }

    fun cycleRepeatMode(deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        val next = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        player.repeatMode = next
    }

    fun toggleShuffle(deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    // --- A-B Loop ---
    fun setAbLoopPointA(deckId: DeckId = DeckId.DECK_1) {
        val pos = getOrCreatePlayer(deckId).currentPosition.coerceAtLeast(0L)
        getOrCreateStateFlow(deckId).update {
            it.copy(abLoop = AbLoopState(startMs = pos, endMs = null, isEnabled = false))
        }
    }

    fun setAbLoopPointB(deckId: DeckId = DeckId.DECK_1) {
        val pos = getOrCreatePlayer(deckId).currentPosition.coerceAtLeast(0L)
        getOrCreateStateFlow(deckId).update { state ->
            val a = state.abLoop.startMs ?: 0L
            if (pos > a + 500L) {
                state.copy(abLoop = AbLoopState(startMs = a, endMs = pos, isEnabled = true))
            } else {
                state
            }
        }
    }

    fun clearAbLoop(deckId: DeckId = DeckId.DECK_1) {
        getOrCreateStateFlow(deckId).update { it.copy(abLoop = AbLoopState()) }
    }

    // --- Sleep Timer ---
    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _primaryDeckState.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        var remainingMs = minutes * 60_000L
        _primaryDeckState.update { it.copy(sleepTimerRemainingMs = remainingMs) }
        sleepTimerJob = scope.launch {
            while (isActive && remainingMs > 0L) {
                delay(1_000L)
                remainingMs = (remainingMs - 1_000L).coerceAtLeast(0L)
                _primaryDeckState.update { it.copy(sleepTimerRemainingMs = remainingMs.takeIf { ms -> ms > 0L }) }
            }
            if (isActive) {
                players.values.forEach { it.pause() }
                _primaryDeckState.update { it.copy(sleepTimerRemainingMs = null) }
            }
        }
    }

    fun cancelSleepTimer() = startSleepTimer(0)

    // --- Audio & Subtitle Tracks ---
    fun selectTrack(option: TrackOption, deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val trackType = if (option.isTextTrack) C.TRACK_TYPE_TEXT else C.TRACK_TYPE_AUDIO
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        if (option.isTextTrack) {
            getOrCreateStateFlow(deckId).update { it.copy(subtitlesEnabled = true) }
        }
    }

    fun setSubtitlesDisabled(disabled: Boolean, deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
            .build()
        getOrCreateStateFlow(deckId).update { it.copy(subtitlesEnabled = !disabled) }
    }

    fun addExternalSubtitle(uri: Uri, displayName: String, deckId: DeckId = DeckId.DECK_1) {
        val player = getOrCreatePlayer(deckId)
        val currentIdx = player.currentMediaItemIndex
        val queue = deckQueues[deckId].orEmpty()
        val item = queue.getOrNull(currentIdx) ?: return
        val positionMs = player.currentPosition
        val wasPlaying = player.playWhenReady

        val mime = guessSubtitleMime(displayName, uri.toString())
        val subConfig = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLanguage("en")
            .setLabel(displayName.substringBeforeLast('.').ifBlank { "External Subtitle" })
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()

        val updatedSubs = deckExternalSubs[deckId].orEmpty() + subConfig
        deckExternalSubs[deckId] = updatedSubs

        val newItem = toMedia3Item(item, updatedSubs)
        player.replaceMediaItem(currentIdx, newItem)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        player.seekTo(currentIdx, positionMs)
        player.playWhenReady = wasPlaying
        getOrCreateStateFlow(deckId).update { it.copy(subtitlesEnabled = true) }
    }

    private fun guessSubtitleMime(name: String, uriStr: String): String {
        val lower = "$name $uriStr".lowercase()
        return when {
            lower.contains(".vtt") -> MimeTypes.TEXT_VTT
            lower.contains(".ass") || lower.contains(".ssa") -> MimeTypes.TEXT_SSA
            lower.contains(".ttml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    private fun updateTracksState(deckId: DeckId, tracks: Tracks) {
        val audioList = mutableListOf<TrackOption>()
        val subList = mutableListOf<TrackOption>()

        tracks.groups.forEachIndexed { gIndex, group ->
            val type = group.type
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (tIndex in 0 until group.length) {
                val format = group.getTrackFormat(tIndex)
                val lang = format.language?.uppercase() ?: ""
                val baseLabel = format.label?.takeIf { it.isNotBlank() }
                    ?: format.language?.takeIf { it.isNotBlank() }
                    ?: "Track ${tIndex + 1}"
                val extra = if (type == C.TRACK_TYPE_AUDIO && format.channelCount > 0) {
                    " (${format.channelCount}ch)"
                } else ""
                val option = TrackOption(
                    groupIndex = gIndex,
                    trackIndex = tIndex,
                    label = baseLabel + extra,
                    language = lang,
                    isSelected = group.isTrackSelected(tIndex),
                    isTextTrack = type == C.TRACK_TYPE_TEXT
                )
                if (type == C.TRACK_TYPE_AUDIO) audioList += option else subList += option
            }
        }

        getOrCreateStateFlow(deckId).update {
            it.copy(audioTracks = audioList, subtitleTracks = subList)
        }
    }

    // --- Equalizer delegation ---
    fun setEqualizerEnabled(enabled: Boolean) {
        equalizerController.setEnabled(enabled)
        persistEqState()
    }

    fun selectEqualizerPreset(index: Int) {
        equalizerController.selectPreset(index)
        persistEqState()
    }

    fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        equalizerController.setBandLevel(bandIndex, levelMb)
        persistEqState()
    }

    private fun persistEqState() {
        val s = equalizerController.state.value
        scope.launch {
            preferencesRepo.setEqualizerState(
                enabled = s.isEnabled,
                presetIndex = s.currentPresetIndex,
                bandLevels = s.bands.map { it.levelMb }
            )
        }
    }

    // --- Helpers & lifecycle ---
    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                players.forEach { (deckId, player) ->
                    val stateFlow = getOrCreateStateFlow(deckId)
                    val current = stateFlow.value
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)

                    val loop = current.abLoop
                    if (loop.isActive && pos >= (loop.endMs ?: Long.MAX_VALUE)) {
                        player.seekTo(loop.startMs ?: 0L)
                    }

                    stateFlow.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf
                        )
                    }
                }
                tickCount++
                if (tickCount % 16 == 0) {
                    persistCurrentPosition()
                }
                delay(250L)
            }
        }
    }

    private fun recordHistoryStart(item: AeMediaItem) {
        scope.launch(Dispatchers.IO) {
            val existing = historyDao.getByUri(item.uriString)
            historyDao.upsert(
                PlaybackHistoryEntity(
                    uriString = item.uriString,
                    title = item.title,
                    artist = item.artist,
                    mimeType = item.mimeType,
                    mediaType = item.type.name,
                    durationMs = item.durationMs,
                    lastPositionMs = existing?.lastPositionMs ?: 0L,
                    artworkUri = item.artworkUri,
                    isFavorite = existing?.isFavorite ?: false,
                    lastPlayedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun persistCurrentPosition() {
        val state = _primaryDeckState.value
        val item = state.currentItem ?: return
        val pos = state.positionMs
        if (pos == lastSavedPositionMs || pos < 1_000L) return
        lastSavedPositionMs = pos
        scope.launch(Dispatchers.IO) {
            historyDao.updatePosition(
                uri = item.uriString,
                positionMs = pos,
                durationMs = state.durationMs.coerceAtLeast(item.durationMs)
            )
        }
    }

    private fun toMedia3Item(
        item: AeMediaItem,
        subtitles: List<MediaItem.SubtitleConfiguration> = emptyList()
    ): MediaItem {
        val extras = Bundle().apply {
            putString("ae_media_type", item.type.name)
            putString("ae_media_id", item.id)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist)
            .setAlbumTitle(item.album.ifBlank { item.folderName })
            .setArtworkUri(item.artworkUri?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(Uri.parse(item.uriString))
            .setMediaMetadata(metadata)
            .setSubtitleConfigurations(subtitles)
            .build()
    }

    fun releaseAll() {
        persistCurrentPosition()
        tickerJob?.cancel()
        sleepTimerJob?.cancel()
        transitionJob?.cancel()
        equalizerController.release()
        players.values.forEach { it.release() }
        players.clear()
    }
}
