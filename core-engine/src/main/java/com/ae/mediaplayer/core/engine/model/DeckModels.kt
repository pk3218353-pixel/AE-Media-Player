package com.ae.mediaplayer.core.engine.model

import com.ae.mediaplayer.core.library.model.AeMediaItem

/**
 * Multi-deck identifiers for the 2-Deck / 4-Deck Audio DJ Studio.
 * All decks are lazily instantiated so zero resources are wasted when unused.
 */
enum class DeckId(val index: Int, val label: String, val shortLabel: String, val defaultSide: CrossfaderSide) {
    DECK_1(0, "Deck A", "A", CrossfaderSide.LEFT),
    DECK_2(1, "Deck B", "B", CrossfaderSide.RIGHT),
    DECK_3(2, "Deck C", "C", CrossfaderSide.LEFT),
    DECK_4(3, "Deck D", "D", CrossfaderSide.RIGHT)
}

enum class CrossfaderSide(val shortLabel: String) {
    LEFT("A"),
    THRU("THRU"),
    RIGHT("B")
}

data class TransitionState(
    val isActive: Boolean = false,
    val targetDeckId: DeckId? = null,
    val directionLabel: String = "",
    val durationSec: Int = 5,
    val progress: Float = 0f
)

data class MasterMixerState(
    val masterVolume: Float = 1.0f,
    val masterMuted: Boolean = false,
    /** -1f = Full Left (A/C), 0f = Equal Center, +1f = Full Right (B/D) */
    val crossfader: Float = 0.0f,
    val transitionDurationSec: Int = 5,
    val activeFocusDeck: DeckId = DeckId.DECK_1,
    val transition: TransitionState = TransitionState(),
    val talkoverDucked: Boolean = false
)

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean,
    val isTextTrack: Boolean
)

data class AbLoopState(
    val startMs: Long? = null,
    val endMs: Long? = null,
    val isEnabled: Boolean = false
) {
    val isActive: Boolean
        get() = isEnabled && startMs != null && endMs != null && endMs > startMs
}

data class EqualizerBand(
    val index: Int,
    val centerFreqHz: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    val levelMb: Int
)

data class EqualizerState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val presetNames: List<String> = emptyList(),
    val currentPresetIndex: Int = 0,
    val bands: List<EqualizerBand> = emptyList()
)

data class DeckState(
    val deckId: DeckId = DeckId.DECK_1,
    val currentItem: AeMediaItem? = null,
    val queue: List<AeMediaItem> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    /** Independent per-deck transition fader multiplier [0f..1f] controlled by transitionToDeck() */
    val transitionGain: Float = 1.0f,
    val effectiveVolume: Float = 1.0f,
    val crossfaderSide: CrossfaderSide = deckId.defaultSide,
    val isAudioOnlyMode: Boolean = false,
    val isLooping: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val repeatMode: Int = 0,
    val shuffleEnabled: Boolean = false,
    val abLoop: AbLoopState = AbLoopState(),
    val sleepTimerRemainingMs: Long? = null,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesEnabled: Boolean = true,
    val errorMessage: String? = null
) {
    val videoAspectRatio: Float
        get() = if (videoWidth > 0 && videoHeight > 0) {
            videoWidth.toFloat() / videoHeight.toFloat()
        } else {
            currentItem?.aspectRatio ?: (16f / 9f)
        }
}
