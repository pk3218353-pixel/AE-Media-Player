package com.ae.mediaplayer.feature.player.mixer

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.audio.DubstepSound
import com.ae.mediaplayer.core.engine.audio.DubstepSynthLibrary
import com.ae.mediaplayer.core.engine.audio.StudioRecorder
import com.ae.mediaplayer.core.engine.audio.StudioRecorderState
import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.engine.model.MasterMixerState
import com.ae.mediaplayer.core.library.model.AeMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@UnstableApi
@HiltViewModel
class DjMixerViewModel @Inject constructor(
    private val deckEngine: DeckEngine,
    private val dubstepLibrary: DubstepSynthLibrary,
    private val studioRecorder: StudioRecorder
) : ViewModel() {

    val masterState: StateFlow<MasterMixerState> = deckEngine.masterState
    val studioState: StateFlow<StudioRecorderState> = studioRecorder.state

    private val _deckCount = MutableStateFlow(2)
    val deckCount: StateFlow<Int> = _deckCount.asStateFlow()

    private val _dubstepSounds = MutableStateFlow<List<DubstepSound>>(emptyList())
    val dubstepSounds: StateFlow<List<DubstepSound>> = _dubstepSounds.asStateFlow()

    init {
        studioRecorder.setTalkoverListener { ducked ->
            deckEngine.setTalkoverDucking(ducked)
        }
        viewModelScope.launch {
            _dubstepSounds.value = dubstepLibrary.ensureGenerated()
        }
    }

    fun deckState(deckId: DeckId): StateFlow<DeckState> = deckEngine.getDeckState(deckId)

    fun setDeckCount(count: Int) {
        _deckCount.value = if (count >= 4) 4 else 2
    }

    /**
     * Always loads as AUDIO ONLY inside the DJ Studio (no video decoding overhead, zero lag).
     */
    fun loadMedia(deckId: DeckId, item: AeMediaItem) {
        deckEngine.playSingle(item, audioOnly = true, deckId = deckId)
    }

    fun loadDubstepIntoDeck(deckId: DeckId, sound: DubstepSound) {
        if (sound.filePath.isBlank()) return
        deckEngine.playSingle(sound.toMediaItem(), audioOnly = true, deckId = deckId)
    }

    fun triggerDubstepPad(soundId: String) {
        dubstepLibrary.triggerPad(soundId, volume = 0.92f)
    }

    fun unloadDeck(deckId: DeckId) = deckEngine.unloadDeck(deckId)
    fun togglePlayPause(deckId: DeckId) = deckEngine.togglePlayPause(deckId)
    fun seekTo(deckId: DeckId, ms: Long) = deckEngine.seekTo(ms, deckId)
    fun nudge(deckId: DeckId, deltaMs: Long) = deckEngine.nudgeDeck(deltaMs, deckId)
    fun setVolume(deckId: DeckId, volume: Float) = deckEngine.setVolume(volume, deckId)
    fun toggleMute(deckId: DeckId) = deckEngine.toggleMute(deckId)
    fun setSpeed(deckId: DeckId, speed: Float) = deckEngine.setPlaybackSpeed(speed, deckId)
    fun toggleLoop(deckId: DeckId) = deckEngine.toggleDeckLoop(deckId)
    fun setCrossfaderSide(deckId: DeckId, side: CrossfaderSide) = deckEngine.setCrossfaderSide(side, deckId)

    fun setCrossfader(pos: Float) = deckEngine.setCrossfader(pos)
    fun setMasterVolume(vol: Float) = deckEngine.setMasterVolume(vol)
    fun toggleMasterMute() = deckEngine.toggleMasterMute()
    fun playAll() = deckEngine.playAllLoadedDecks()
    fun pauseAll() = deckEngine.pauseAllDecks()
    fun syncAllToDeckA() {
        val speedA = deckEngine.getDeckState(DeckId.DECK_1).value.playbackSpeed
        deckEngine.syncAllDeckSpeeds(speedA)
    }

    // Smooth individual transitions (0s cut, 10s, 20s, 30s overlap) & Cue-muted preview
    fun setTransitionDurationSec(seconds: Int) = deckEngine.setTransitionDurationSec(seconds)
    fun transitionToDeck(targetDeckId: DeckId) = deckEngine.transitionToDeck(targetDeckId)
    fun playCueMuted(deckId: DeckId) = deckEngine.playCueMuted(deckId)
    fun transitionToRight() = deckEngine.transitionBetweenSides(toRight = true)
    fun transitionToLeft() = deckEngine.transitionBetweenSides(toRight = false)
    fun cancelTransition() = deckEngine.cancelTransition()

    // Studio Mic & Recording
    fun setMicEnabled(enabled: Boolean) = studioRecorder.setMicEnabled(enabled)
    fun setMicGain(gain: Float) = studioRecorder.setMicGain(gain)
    fun setMicMonitorEnabled(enabled: Boolean) = studioRecorder.setMicMonitorEnabled(enabled)
    fun setTalkoverEnabled(enabled: Boolean) = studioRecorder.setTalkoverEnabled(enabled)
    fun startRecording(resultCode: Int? = null, projectionData: Intent? = null) =
        studioRecorder.startRecording(resultCode, projectionData)
    fun stopRecording() = studioRecorder.stopRecording()
    fun clearStudioStatus() = studioRecorder.clearStatusMessage()
}
