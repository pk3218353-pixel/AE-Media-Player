package com.ae.mediaplayer.feature.player.mixer

import androidx.lifecycle.ViewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.engine.model.MasterMixerState
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@UnstableApi
@HiltViewModel
class DjMixerViewModel @Inject constructor(
    private val deckEngine: DeckEngine
) : ViewModel() {

    val masterState: StateFlow<MasterMixerState> = deckEngine.masterState

    fun deckState(deckId: DeckId): StateFlow<DeckState> = deckEngine.getDeckState(deckId)

    fun playerFor(deckId: DeckId): ExoPlayer = deckEngine.getOrCreatePlayer(deckId)

    fun loadMedia(deckId: DeckId, item: AeMediaItem, audioOnly: Boolean = item.type == AeMediaType.AUDIO) {
        deckEngine.playSingle(item, audioOnly = audioOnly, deckId = deckId)
    }

    fun unloadDeck(deckId: DeckId) = deckEngine.unloadDeck(deckId)
    fun togglePlayPause(deckId: DeckId) = deckEngine.togglePlayPause(deckId)
    fun seekTo(deckId: DeckId, ms: Long) = deckEngine.seekTo(ms, deckId)
    fun nudge(deckId: DeckId, deltaMs: Long) = deckEngine.nudgeDeck(deltaMs, deckId)
    fun setVolume(deckId: DeckId, volume: Float) = deckEngine.setVolume(volume, deckId)
    fun toggleMute(deckId: DeckId) = deckEngine.toggleMute(deckId)
    fun setSpeed(deckId: DeckId, speed: Float) = deckEngine.setPlaybackSpeed(speed, deckId)
    fun toggleAudioOnly(deckId: DeckId) = deckEngine.toggleAudioOnlyMode(deckId)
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
}
