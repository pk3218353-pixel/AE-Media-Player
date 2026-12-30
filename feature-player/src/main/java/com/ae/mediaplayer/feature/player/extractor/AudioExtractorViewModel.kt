package com.ae.mediaplayer.feature.player.extractor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.audio.AudioExtractorEngine
import com.ae.mediaplayer.core.engine.audio.AudioExtractorUtils
import com.ae.mediaplayer.core.engine.audio.ExtractFormat
import com.ae.mediaplayer.core.engine.audio.ExtractResult
import com.ae.mediaplayer.core.engine.audio.ExtractedAudioTrack
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AudioExtractorUiState(
    val sourceUri: Uri? = null,
    val sourceTitle: String = "",
    val tracks: List<ExtractedAudioTrack> = emptyList(),
    val selectedTrackIndex: Int = 0,
    val selectedFormat: ExtractFormat = ExtractFormat.M4A,
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val isInspecting: Boolean = false,
    val isExtracting: Boolean = false,
    val progress: Float = 0f,
    val result: ExtractResult? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedTrack: ExtractedAudioTrack?
        get() = tracks.getOrNull(selectedTrackIndex)
    val trimLengthMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(0L)
}

@UnstableApi
@HiltViewModel
class AudioExtractorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deckEngine: DeckEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(AudioExtractorUiState())
    val uiState: StateFlow<AudioExtractorUiState> = _uiState.asStateFlow()

    private var extractJob: Job? = null

    fun loadVideo(uri: Uri, titleOverride: String? = null) {
        cancelExtraction()
        val displayTitle = titleOverride?.takeIf { it.isNotBlank() }
            ?: queryDisplayName(uri)?.substringBeforeLast('.')
            ?: uri.lastPathSegment?.substringBeforeLast('.')
            ?: "Video"

        _uiState.update {
            AudioExtractorUiState(
                sourceUri = uri,
                sourceTitle = displayTitle,
                isInspecting = true,
                statusMessage = "Inspecting audio tracks..."
            )
        }

        viewModelScope.launch {
            runCatching {
                AudioExtractorEngine.inspectAudioTracks(context, uri)
            }.onSuccess { tracks ->
                val dur = tracks.firstOrNull()?.durationMs ?: 0L
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        tracks = tracks,
                        selectedTrackIndex = 0,
                        durationMs = dur,
                        trimStartMs = 0L,
                        trimEndMs = dur,
                        statusMessage = if (tracks.isEmpty()) null else "Found ${tracks.size} audio track(s)",
                        errorMessage = if (tracks.isEmpty()) "No audio track found in this video." else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        errorMessage = "Could not inspect video: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun selectTrack(index: Int) {
        val track = _uiState.value.tracks.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                selectedTrackIndex = index,
                durationMs = track.durationMs,
                trimStartMs = 0L,
                trimEndMs = track.durationMs,
                result = null
            )
        }
    }

    fun selectFormat(format: ExtractFormat) {
        _uiState.update { it.copy(selectedFormat = format, statusMessage = null) }
    }

    fun setTrimStart(ms: Long) {
        val st = _uiState.value
        val (s, e) = AudioExtractorUtils.clampTrimRange(ms, st.trimEndMs, st.durationMs)
        _uiState.update { it.copy(trimStartMs = s, trimEndMs = e) }
    }

    fun setTrimEnd(ms: Long) {
        val st = _uiState.value
        val (s, e) = AudioExtractorUtils.clampTrimRange(st.trimStartMs, ms, st.durationMs)
        _uiState.update { it.copy(trimStartMs = s, trimEndMs = e) }
    }

    fun resetTrimToFull() {
        val dur = _uiState.value.durationMs
        _uiState.update { it.copy(trimStartMs = 0L, trimEndMs = dur) }
    }

    fun startExtraction() {
        val st = _uiState.value
        val uri = st.sourceUri ?: return
        val track = st.selectedTrack ?: return
        if (st.isExtracting) return

        extractJob?.cancel()
        _uiState.update {
            it.copy(
                isExtracting = true,
                progress = 0f,
                result = null,
                errorMessage = null,
                statusMessage = "Extracting audio..."
            )
        }

        extractJob = viewModelScope.launch {
            try {
                val res = AudioExtractorEngine.extractAudio(
                    context = context,
                    sourceUri = uri,
                    sourceTitle = st.sourceTitle,
                    track = track,
                    requestedFormat = st.selectedFormat,
                    startMs = st.trimStartMs,
                    endMs = st.trimEndMs,
                    onProgress = { frac ->
                        _uiState.update { it.copy(progress = frac) }
                    }
                )
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        progress = 1f,
                        result = res,
                        statusMessage = res.usedFallbackNote ?: "Saved to Music/AE Media Player/Extracted/${res.fileName}"
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(isExtracting = false, progress = 0f, statusMessage = "Extraction cancelled")
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        progress = 0f,
                        errorMessage = "Extraction failed: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun cancelExtraction() {
        extractJob?.cancel()
        extractJob = null
    }

    fun playExtracted(onOpenPlayer: () -> Unit) {
        val res = _uiState.value.result ?: return
        val item = AeMediaItem(
            id = "ext_audio_${res.uri.hashCode()}",
            title = res.fileName.substringBeforeLast('.'),
            artist = "Extracted Audio (${res.actualFormat.label})",
            album = "Extracted",
            uriString = res.uri.toString(),
            mimeType = if (res.actualFormat == ExtractFormat.M4A) "audio/mp4" else "audio/wav",
            type = AeMediaType.AUDIO,
            durationMs = _uiState.value.trimLengthMs,
            sizeBytes = res.sizeBytes,
            folderName = "Extracted"
        )
        deckEngine.playSingle(item, audioOnly = true, deckId = DeckId.DECK_1)
        onOpenPlayer()
    }

    fun sendExtractedToDeck(deckId: DeckId, onSent: () -> Unit) {
        val res = _uiState.value.result ?: return
        val item = AeMediaItem(
            id = "ext_audio_${res.uri.hashCode()}",
            title = res.fileName.substringBeforeLast('.'),
            artist = "Extracted (${res.actualFormat.label})",
            album = "Extracted",
            uriString = res.uri.toString(),
            mimeType = if (res.actualFormat == ExtractFormat.M4A) "audio/mp4" else "audio/wav",
            type = AeMediaType.AUDIO,
            durationMs = _uiState.value.trimLengthMs,
            sizeBytes = res.sizeBytes,
            folderName = "Extracted"
        )
        deckEngine.playSingle(item, audioOnly = true, deckId = deckId)
        _uiState.update { it.copy(statusMessage = "Loaded into ${deckId.label}") }
        onSent()
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
