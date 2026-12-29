package com.ae.mediaplayer.core.engine.audio

import android.media.audiofx.Equalizer
import com.ae.mediaplayer.core.engine.model.EqualizerBand
import com.ae.mediaplayer.core.engine.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Open-source wrapper over Android's built-in [Equalizer] AudioEffect.
 * Safely degrades if a device/emulator does not expose hardware EQ effects.
 */
@Singleton
class AeEqualizerController @Inject constructor() {
    private var equalizer: Equalizer? = null
    private var boundSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachToAudioSession(
        audioSessionId: Int,
        initialEnabled: Boolean = false,
        initialPreset: Int = 0,
        initialLevels: List<Int> = emptyList()
    ) {
        if (audioSessionId == 0 || audioSessionId == boundSessionId) return
        release()
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            boundSessionId = audioSessionId
            eq.enabled = initialEnabled

            val numPresets = eq.numberOfPresets.toInt()
            if (initialLevels.isNotEmpty() && initialLevels.size == eq.numberOfBands.toInt()) {
                initialLevels.forEachIndexed { idx, level ->
                    val range = eq.bandLevelRange
                    val clamped = level.coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                    eq.setBandLevel(idx.toShort(), clamped)
                }
            } else if (initialPreset in 0 until numPresets) {
                eq.usePreset(initialPreset.toShort())
            }
            refreshState(initialPreset.coerceIn(0, (numPresets - 1).coerceAtLeast(0)))
        }.onFailure {
            _state.value = EqualizerState(isSupported = false)
        }
    }

    fun setEnabled(enabled: Boolean) {
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = enabled
            refreshState(_state.value.currentPresetIndex)
        }
    }

    fun selectPreset(presetIndex: Int) {
        val eq = equalizer ?: return
        runCatching {
            if (presetIndex in 0 until eq.numberOfPresets.toInt()) {
                eq.usePreset(presetIndex.toShort())
                refreshState(presetIndex)
            }
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0].toInt(), range[1].toInt()).toShort()
            eq.setBandLevel(bandIndex.toShort(), clamped)
            refreshState(_state.value.currentPresetIndex)
        }
    }

    private fun refreshState(presetIdx: Int) {
        val eq = equalizer ?: return
        val range = eq.bandLevelRange
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()
        val presets = (0 until eq.numberOfPresets.toInt()).map { eq.getPresetName(it.toShort()) }
        val bands = (0 until eq.numberOfBands.toInt()).map { i ->
            EqualizerBand(
                index = i,
                centerFreqHz = eq.getCenterFreq(i.toShort()) / 1000,
                minLevelMb = minMb,
                maxLevelMb = maxMb,
                levelMb = eq.getBandLevel(i.toShort()).toInt()
            )
        }
        _state.value = EqualizerState(
            isSupported = true,
            isEnabled = eq.enabled,
            presetNames = presets,
            currentPresetIndex = presetIdx,
            bands = bands
        )
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
        boundSessionId = 0
    }
}
