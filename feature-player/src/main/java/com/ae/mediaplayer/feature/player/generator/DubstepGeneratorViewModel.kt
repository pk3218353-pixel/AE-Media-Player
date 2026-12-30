package com.ae.mediaplayer.feature.player.generator

import android.content.Context
import android.media.AudioTrack
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.audio.DubstepEngineType
import com.ae.mediaplayer.core.engine.audio.DubstepLfoRate
import com.ae.mediaplayer.core.engine.audio.DubstepPatch
import com.ae.mediaplayer.core.engine.audio.DubstepRootNote
import com.ae.mediaplayer.core.engine.audio.DubstepSynthEngine
import com.ae.mediaplayer.core.engine.model.DeckId
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class DubstepGeneratorUiState(
    val patch: DubstepPatch = DubstepPatch(),
    val waveformPeaks: FloatArray = FloatArray(80),
    val isSynthesizing: Boolean = false,
    val isPreviewing: Boolean = false,
    val lastSavedUri: Uri? = null,
    val lastSavedName: String? = null,
    val statusMessage: String? = null
)

@UnstableApi
@HiltViewModel
class DubstepGeneratorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deckEngine: DeckEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(DubstepGeneratorUiState())
    val uiState: StateFlow<DubstepGeneratorUiState> = _uiState.asStateFlow()

    private var previewJob: Job? = null
    private var synthJob: Job? = null
    private var previewTrack: AudioTrack? = null
    private var cachedPcm: ShortArray? = null
    private var cachedPatch: DubstepPatch? = null

    init {
        refreshWaveform(_uiState.value.patch)
    }

    fun setEngine(engine: DubstepEngineType) = updatePatch { it.copy(engine = engine) }
    fun setBpm(bpm: Int) = updatePatch { it.copy(bpm = bpm.coerceIn(80, 180)) }
    fun setBars(bars: Int) = updatePatch { it.copy(bars = bars.coerceIn(1, 8)) }
    fun setRootNote(note: DubstepRootNote) = updatePatch { it.copy(rootNote = note) }
    fun setLfoRate(rate: DubstepLfoRate) = updatePatch { it.copy(lfoRate = rate) }
    fun setCutoff(v: Float) = updatePatch { it.copy(filterCutoff = v.coerceIn(0f, 1f)) }
    fun setGrit(v: Float) = updatePatch { it.copy(gritDrive = v.coerceIn(0f, 1f)) }
    fun setSubLevel(v: Float) = updatePatch { it.copy(subLevel = v.coerceIn(0f, 1f)) }
    fun setEcho(v: Float) = updatePatch { it.copy(echoAmount = v.coerceIn(0f, 0.75f)) }

    fun randomize() {
        stopPreview()
        updatePatch { DubstepPatch.random() }
    }

    private fun updatePatch(transform: (DubstepPatch) -> DubstepPatch) {
        val next = transform(_uiState.value.patch)
        _uiState.update { it.copy(patch = next) }
        refreshWaveform(next)
    }

    private fun refreshWaveform(patch: DubstepPatch) {
        synthJob?.cancel()
        synthJob = viewModelScope.launch(Dispatchers.Default) {
            delay(50L) // debounce slider drags cleanly
            val previewPcm = DubstepSynthEngine.synthesizePcm(patch, sampleRate = 8_000)
            val peaks = DubstepSynthEngine.computeWaveformPeaks(previewPcm, buckets = 80)
            _uiState.update { it.copy(waveformPeaks = peaks) }
        }
    }

    private suspend fun renderFullPcm(patch: DubstepPatch): ShortArray = withContext(Dispatchers.Default) {
        if (cachedPatch == patch && cachedPcm != null) {
            return@withContext cachedPcm!!
        }
        val pcm = DubstepSynthEngine.synthesizePcm(patch, DubstepSynthEngine.SAMPLE_RATE)
        cachedPcm = pcm
        cachedPatch = patch
        pcm
    }

    fun togglePreview() {
        if (_uiState.value.isPreviewing) {
            stopPreview()
            return
        }
        val patch = _uiState.value.patch
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(isSynthesizing = true, statusMessage = null) }
            val pcm = renderFullPcm(patch)
            val peaks = withContext(Dispatchers.Default) {
                DubstepSynthEngine.computeWaveformPeaks(pcm, buckets = 80)
            }
            _uiState.update { it.copy(isSynthesizing = false, isPreviewing = true, waveformPeaks = peaks) }
            runCatching {
                stopAudioTrackOnly()
                val track = DubstepSynthEngine.buildPreviewTrack(pcm)
                previewTrack = track
                track.play()
                delay(patch.durationMs + 120L)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Preview error: ${err.localizedMessage}") }
            }
            stopAudioTrackOnly()
            _uiState.update { it.copy(isPreviewing = false) }
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        stopAudioTrackOnly()
        _uiState.update { it.copy(isPreviewing = false, isSynthesizing = false) }
    }

    private fun stopAudioTrackOnly() {
        runCatching { previewTrack?.stop() }
        runCatching { previewTrack?.release() }
        previewTrack = null
    }

    fun sendToDeck(deckId: DeckId, onSent: () -> Unit) {
        stopPreview()
        val patch = _uiState.value.patch
        viewModelScope.launch {
            _uiState.update { it.copy(isSynthesizing = true, statusMessage = "Sending to ${deckId.label}...") }
            val pcm = renderFullPcm(patch)
            val (_, mediaItem) = DubstepSynthEngine.writeTempPatchWav(context, patch, pcm)
            deckEngine.playSingle(mediaItem, audioOnly = true, deckId = deckId)
            _uiState.update {
                it.copy(
                    isSynthesizing = false,
                    statusMessage = "Loaded into ${deckId.label}: ${patch.displayTitle()}"
                )
            }
            onSent()
        }
    }

    fun saveWav() {
        val patch = _uiState.value.patch
        viewModelScope.launch {
            _uiState.update { it.copy(isSynthesizing = true, statusMessage = "Exporting WAV...") }
            val pcm = renderFullPcm(patch)
            val exported = DubstepSynthEngine.exportPatchToMediaStore(context, patch, pcm)
            if (exported != null) {
                _uiState.update {
                    it.copy(
                        isSynthesizing = false,
                        lastSavedUri = exported.first,
                        lastSavedName = exported.second,
                        statusMessage = "Saved to Music/AE Media Player/Dubstep/${exported.second}"
                    )
                }
            } else {
                _uiState.update { it.copy(isSynthesizing = false, statusMessage = "Export failed") }
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        stopPreview()
        super.onCleared()
    }
}
