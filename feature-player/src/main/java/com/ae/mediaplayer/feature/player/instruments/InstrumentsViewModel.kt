package com.ae.mediaplayer.feature.player.instruments

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.audio.DubstepSynthLibrary
import com.ae.mediaplayer.core.engine.audio.PianoSoundType
import com.ae.mediaplayer.core.engine.audio.RealPianoSynth
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class PianoEvent(
    val offsetMs: Long,
    val midiNote: Int,
    val soundType: PianoSoundType,
    val isNoteOn: Boolean,
    val pointerId: Int
)

data class InstrumentsUiState(
    val pianoSound: PianoSoundType = PianoSoundType.GRAND,
    val octave: Int = 3, // C3-C5 full 2-octave sweet spot
    val isRecording: Boolean = false,
    val isRendering: Boolean = false,
    val sustainPedal: Boolean = false,
    val wheelBendSemitones: Float = 0f,
    val recordedCount: Int = 0,
    val lastSavedUri: Uri? = null,
    val lastSavedName: String? = null,
    val statusMessage: String? = null
)

@UnstableApi
@HiltViewModel
class InstrumentsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deckEngine: DeckEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(InstrumentsUiState())
    val uiState: StateFlow<InstrumentsUiState> = _uiState.asStateFlow()

    private val realPiano = RealPianoSynth()
    private val recordedEvents = mutableListOf<PianoEvent>()
    private var recordStartTimeMs: Long = 0L

    init {
        realPiano.start()
    }

    fun setPianoSound(sound: PianoSoundType) {
        realPiano.soundType = sound
        _uiState.update { it.copy(pianoSound = sound) }
    }

    fun setOctave(octave: Int) {
        realPiano.releaseAll()
        _uiState.update { it.copy(octave = octave.coerceIn(2, 4)) }
    }

    fun toggleSustainPedal() {
        val next = !_uiState.value.sustainPedal
        realPiano.sustainPedal = next
        _uiState.update { it.copy(sustainPedal = next) }
    }

    fun setWheelBend(semitones: Float) {
        val clamped = semitones.coerceIn(-3.0f, 3.0f)
        realPiano.globalPitchBendSemitones = clamped.toDouble()
        _uiState.update { it.copy(wheelBendSemitones = clamped) }
    }

    fun onPianoNoteOn(pointerId: Int, midiNote: Int) {
        realPiano.noteOn(pointerId, midiNote)
        val state = _uiState.value
        if (state.isRecording) {
            val offset = (System.currentTimeMillis() - recordStartTimeMs).coerceAtLeast(0L)
            synchronized(recordedEvents) {
                recordedEvents += PianoEvent(offset, midiNote, state.pianoSound, isNoteOn = true, pointerId = pointerId)
            }
            _uiState.update { it.copy(recordedCount = it.recordedCount + 1) }
        }
    }

    fun onPianoPitchBend(pointerId: Int, semitones: Float) {
        realPiano.updatePitchBend(pointerId, semitones.toDouble())
    }

    fun onPianoNoteOff(pointerId: Int) {
        realPiano.noteOff(pointerId)
        if (_uiState.value.isRecording) {
            val offset = (System.currentTimeMillis() - recordStartTimeMs).coerceAtLeast(0L)
            synchronized(recordedEvents) {
                recordedEvents += PianoEvent(offset, 0, _uiState.value.pianoSound, isNoteOn = false, pointerId = pointerId)
            }
        }
    }

    fun toggleRecordPhrase() {
        val state = _uiState.value
        if (state.isRecording) {
            _uiState.update {
                it.copy(
                    isRecording = false,
                    statusMessage = if (it.recordedCount == 0) "No notes recorded" else "${it.recordedCount} notes captured"
                )
            }
        } else {
            recordStartTimeMs = System.currentTimeMillis()
            synchronized(recordedEvents) { recordedEvents.clear() }
            _uiState.update {
                it.copy(isRecording = true, recordedCount = 0, statusMessage = "Recording piano...")
            }
        }
    }

    fun clearPhrase() {
        synchronized(recordedEvents) { recordedEvents.clear() }
        _uiState.update { it.copy(isRecording = false, recordedCount = 0, statusMessage = "Cleared") }
    }

    private suspend fun renderRecordedPcm(): ShortArray = withContext(Dispatchers.Default) {
        val events = synchronized(recordedEvents) { recordedEvents.sortedBy { it.offsetMs } }
        if (events.isEmpty()) return@withContext ShortArray(0)

        val offline = RealPianoSynth(RealPianoSynth.DEFAULT_SAMPLE_RATE).apply {
            sustainPedal = _uiState.value.sustainPedal
            soundType = _uiState.value.pianoSound
        }
        val endMs = (events.maxOf { it.offsetMs } + 2_200L).coerceAtMost(60_000L)
        val totalSamples = ((endMs / 1000.0) * RealPianoSynth.DEFAULT_SAMPLE_RATE).toInt()
        val out = ShortArray(totalSamples)
        val chunk = ShortArray(256)
        var eventIdx = 0
        var written = 0

        while (written < totalSamples) {
            val curMs = (written * 1000L) / RealPianoSynth.DEFAULT_SAMPLE_RATE
            while (eventIdx < events.size && events[eventIdx].offsetMs <= curMs) {
                val ev = events[eventIdx++]
                offline.soundType = ev.soundType
                if (ev.isNoteOn) offline.noteOn(ev.pointerId, ev.midiNote) else offline.noteOff(ev.pointerId)
            }
            val n = minOf(chunk.size, totalSamples - written)
            val slice = if (n == chunk.size) chunk else ShortArray(n)
            offline.renderChunk(slice)
            System.arraycopy(slice, 0, out, written, n)
            written += n
        }
        out
    }

    fun sendPhraseToDeck(deckId: DeckId, onSent: () -> Unit) {
        if (_uiState.value.recordedCount == 0) {
            _uiState.update { it.copy(statusMessage = "Tap REC and play some notes first") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Rendering to ${deckId.label}...") }
            val pcm = renderRecordedPcm()
            val item = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "piano_loops").apply { mkdirs() }
                val file = File(dir, "piano_loop.wav")
                DubstepSynthLibrary.writeWavFile(file, pcm, RealPianoSynth.DEFAULT_SAMPLE_RATE)
                AeMediaItem(
                    id = "piano_${System.currentTimeMillis()}",
                    title = "${_uiState.value.pianoSound.label} Loop",
                    artist = "AE Acoustic Piano",
                    album = "Piano Recordings",
                    uriString = Uri.fromFile(file).toString(),
                    mimeType = "audio/wav",
                    type = AeMediaType.AUDIO,
                    durationMs = (pcm.size * 1000L) / RealPianoSynth.DEFAULT_SAMPLE_RATE,
                    folderName = "Piano"
                )
            }
            deckEngine.playSingle(item, audioOnly = true, deckId = deckId)
            _uiState.update { it.copy(isRendering = false, statusMessage = "Loaded into ${deckId.label}") }
            onSent()
        }
    }

    fun savePhraseWav() {
        if (_uiState.value.recordedCount == 0) {
            _uiState.update { it.copy(statusMessage = "Tap REC and play some notes first") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Saving WAV...") }
            val pcm = renderRecordedPcm()
            val exported = withContext(Dispatchers.IO) {
                if (pcm.isEmpty()) return@withContext null
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val fileName = "AE_Piano_${stamp}.wav"
                val temp = File(context.cacheDir, "piano_export_tmp.wav")
                DubstepSynthLibrary.writeWavFile(temp, pcm, RealPianoSynth.DEFAULT_SAMPLE_RATE)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AE Media Player/Piano")
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                    resolver.openOutputStream(uri)?.use { out ->
                        temp.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri to fileName
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Piano").apply { mkdirs() }
                    val dest = File(dir, fileName)
                    temp.copyTo(dest, overwrite = true)
                    Uri.fromFile(dest) to fileName
                }
            }
            if (exported != null) {
                _uiState.update {
                    it.copy(
                        isRendering = false,
                        lastSavedUri = exported.first,
                        lastSavedName = exported.second,
                        statusMessage = "Saved to Music/AE Media Player/Piano/${exported.second}"
                    )
                }
            } else {
                _uiState.update { it.copy(isRendering = false, statusMessage = "Save failed") }
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        realPiano.stop()
        super.onCleared()
    }
}
