package com.ae.mediaplayer.feature.player

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.engine.model.EqualizerState
import com.ae.mediaplayer.core.engine.model.TrackOption
import com.ae.mediaplayer.core.library.db.PlaybackHistoryDao
import com.ae.mediaplayer.core.library.model.AePlayerPreferences
import com.ae.mediaplayer.core.library.preferences.AePreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@UnstableApi
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val deckEngine: DeckEngine,
    private val preferencesRepo: AePreferencesRepository,
    private val historyDao: PlaybackHistoryDao
) : ViewModel() {

    val deckState: StateFlow<DeckState> = deckEngine.primaryDeckState
    val equalizerState: StateFlow<EqualizerState> = deckEngine.equalizerState
    val preferences: StateFlow<AePlayerPreferences> = preferencesRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AePlayerPreferences())

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite.asStateFlow()

    val exoPlayer: ExoPlayer
        get() = deckEngine.getOrCreatePlayer(DeckId.DECK_1)

    init {
        viewModelScope.launch {
            deckEngine.primaryDeckState.collect { state ->
                val uri = state.currentItem?.uriString ?: return@collect
                val entity = historyDao.getByUri(uri)
                _isFavorite.value = entity?.isFavorite == true
            }
        }
    }

    fun togglePlayPause() = deckEngine.togglePlayPause()
    fun play() = deckEngine.play()
    fun pause() = deckEngine.pause()
    fun stopAndClear() = deckEngine.stopAndClear(DeckId.DECK_1)
    fun seekTo(ms: Long) = deckEngine.seekTo(ms)
    fun seekBy(deltaMs: Long) = deckEngine.seekBy(deltaMs)
    fun skipNext() = deckEngine.skipNext()
    fun skipPrevious() = deckEngine.skipPrevious()
    fun toggleAudioOnlyMode() = deckEngine.toggleAudioOnlyMode()
    fun setAudioOnlyMode(audioOnly: Boolean) = deckEngine.setAudioOnlyMode(audioOnly)
    fun setPlaybackSpeed(speed: Float) = deckEngine.setPlaybackSpeed(speed)
    fun cycleRepeatMode() = deckEngine.cycleRepeatMode()
    fun toggleShuffle() = deckEngine.toggleShuffle()
    fun toggleMute() = deckEngine.toggleMute()

    fun setAbLoopPointA() = deckEngine.setAbLoopPointA()
    fun setAbLoopPointB() = deckEngine.setAbLoopPointB()
    fun clearAbLoop() = deckEngine.clearAbLoop()

    fun startSleepTimer(minutes: Int) = deckEngine.startSleepTimer(minutes)
    fun cancelSleepTimer() = deckEngine.cancelSleepTimer()

    fun selectTrack(option: TrackOption) = deckEngine.selectTrack(option)
    fun setSubtitlesDisabled(disabled: Boolean) = deckEngine.setSubtitlesDisabled(disabled)
    fun addExternalSubtitle(uri: Uri, displayName: String) = deckEngine.addExternalSubtitle(uri, displayName)

    fun setEqualizerEnabled(enabled: Boolean) = deckEngine.setEqualizerEnabled(enabled)
    fun selectEqualizerPreset(index: Int) = deckEngine.selectEqualizerPreset(index)
    fun setEqualizerBandLevel(index: Int, levelMb: Int) = deckEngine.setEqualizerBandLevel(index, levelMb)

    fun jumpToQueueIndex(index: Int) {
        val queue = deckState.value.queue
        if (index in queue.indices) {
            deckEngine.playQueue(queue, startIndex = index, audioOnly = deckState.value.isAudioOnlyMode)
        }
    }

    fun toggleFavorite() {
        val uri = deckState.value.currentItem?.uriString ?: return
        val next = !_isFavorite.value
        _isFavorite.value = next
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.setFavorite(uri, next)
        }
    }
}
