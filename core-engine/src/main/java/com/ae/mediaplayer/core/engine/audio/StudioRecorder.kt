package com.ae.mediaplayer.core.engine.audio

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.ae.mediaplayer.core.engine.mixer.MixerMath
import com.ae.mediaplayer.core.engine.service.RecordingCaptureService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class StudioRecorderState(
    val isMicEnabled: Boolean = false,
    val isMicMonitorEnabled: Boolean = false,
    val isTalkoverEnabled: Boolean = false,
    val micGain: Float = 1.0f,
    val micLevel: Float = 0f,
    val isRecording: Boolean = false,
    val captureModeLabel: String = "IDLE",
    val elapsedMs: Long = 0L,
    val lastExportUri: Uri? = null,
    val lastExportName: String? = null,
    val statusMessage: String? = null
)

/**
 * Open-source 44.1kHz 16-bit PCM WAV Studio Recorder & Live Mic Voice Engine.
 * - Live Mic Studio: real-time VU meter, gain fader, optional monitor loopback, and Talkover ducking.
 * - Mix Recording: captures internal deck/FX audio via [AudioPlaybackCapture] (Android 10+ MediaProjection)
 *   and smoothly blends in live microphone audio using soft-clipping ([MixerMath.softMixPcm16]).
 * - Gracefully falls back to MIC-only recording if MediaProjection is unavailable/denied.
 * - Exports finished WAV tracks directly to `Music/AE Media Player/Mixes/` via MediaStore.
 */
@Singleton
class StudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 44_100
    private val chunkSamples = 2_048

    private val _state = MutableStateFlow(StudioRecorderState())
    val state: StateFlow<StudioRecorderState> = _state.asStateFlow()

    private var micJob: Job? = null
    private var recordJob: Job? = null
    private var timerJob: Job? = null

    private var micRecord: AudioRecord? = null
    private var playbackRecord: AudioRecord? = null
    private var monitorTrack: AudioTrack? = null
    private var activeProjection: MediaProjection? = null

    @Volatile
    private var latestMicBuffer = ShortArray(chunkSamples)

    @Volatile
    private var onTalkoverDuckChanged: ((Boolean) -> Unit)? = null

    fun setTalkoverListener(listener: (Boolean) -> Unit) {
        onTalkoverDuckChanged = listener
    }

    @SuppressLint("MissingPermission")
    fun setMicEnabled(enabled: Boolean) {
        if (!enabled) {
            stopMic()
            return
        }
        if (_state.value.isMicEnabled) return
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSamples * 2)

        runCatching {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                _state.update { it.copy(statusMessage = "Mic unavailable on this device") }
                return
            }
            micRecord = rec
            rec.startRecording()
            _state.update { it.copy(isMicEnabled = true, statusMessage = "Mic Live") }
            if (_state.value.isTalkoverEnabled) onTalkoverDuckChanged?.invoke(true)

            micJob?.cancel()
            micJob = scope.launch {
                val readBuf = ShortArray(chunkSamples)
                while (isActive) {
                    val read = rec.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        val gain = _state.value.micGain
                        val scaled = ShortArray(read)
                        for (i in 0 until read) {
                            val s = (readBuf[i] * gain).toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            scaled[i] = s.toShort()
                        }
                        if (scaled.size == chunkSamples) {
                            latestMicBuffer = scaled
                        } else {
                            val pad = ShortArray(chunkSamples)
                            System.arraycopy(scaled, 0, pad, 0, scaled.size.coerceAtMost(chunkSamples))
                            latestMicBuffer = pad
                        }
                        val rms = MixerMath.computeRmsLevel(scaled, read)
                        _state.update { it.copy(micLevel = rms) }

                        if (_state.value.isMicMonitorEnabled) {
                            ensureMonitorTrack()?.write(scaled, 0, read)
                        }
                    }
                }
            }
        }.onFailure { err ->
            _state.update { it.copy(statusMessage = "Mic error: ${err.localizedMessage}") }
        }
    }

    private fun stopMic() {
        micJob?.cancel()
        micJob = null
        runCatching { micRecord?.stop() }
        runCatching { micRecord?.release() }
        micRecord = null
        releaseMonitorTrack()
        latestMicBuffer = ShortArray(chunkSamples)
        onTalkoverDuckChanged?.invoke(false)
        _state.update { it.copy(isMicEnabled = false, micLevel = 0f, isMicMonitorEnabled = false) }
    }

    fun setMicGain(gain: Float) {
        _state.update { it.copy(micGain = gain.coerceIn(0f, 2.2f)) }
    }

    fun setMicMonitorEnabled(enabled: Boolean) {
        _state.update { it.copy(isMicMonitorEnabled = enabled) }
        if (!enabled) releaseMonitorTrack()
    }

    fun setTalkoverEnabled(enabled: Boolean) {
        _state.update { it.copy(isTalkoverEnabled = enabled) }
        onTalkoverDuckChanged?.invoke(enabled && _state.value.isMicEnabled)
    }

    private fun ensureMonitorTrack(): AudioTrack? {
        monitorTrack?.let { return it }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSamples * 2)
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    monitorTrack = it
                }
        }.getOrNull()
    }

    private fun releaseMonitorTrack() {
        runCatching { monitorTrack?.stop() }
        runCatching { monitorTrack?.release() }
        monitorTrack = null
    }

    /**
     * Starts recording the DJ deck mix (internal playback via [MediaProjection] on Android 10+,
     * blended with live Mic when enabled). On Android 14+, starts the foreground capture service
     * BEFORE resolving [MediaProjection] to comply with foregroundServiceType rules.
     */
    @SuppressLint("MissingPermission")
    fun startRecording(resultCode: Int? = null, projectionData: Intent? = null) {
        if (_state.value.isRecording) return

        val usePlaybackCapture = resultCode != null &&
            projectionData != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        if (!usePlaybackCapture && !_state.value.isMicEnabled) {
            _state.update { it.copy(statusMessage = "Allow audio capture or enable Mic to record") }
            return
        }

        if (usePlaybackCapture) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, RecordingCaptureService::class.java)
                )
            }
        }

        val tempFile = File(context.cacheDir, "ae_mix_temp.wav")
        val modeLabel = when {
            usePlaybackCapture && _state.value.isMicEnabled -> "REC MIX+MIC"
            usePlaybackCapture -> "REC MIX"
            else -> "REC MIC"
        }

        _state.update {
            it.copy(
                isRecording = true,
                captureModeLabel = modeLabel,
                elapsedMs = 0L,
                statusMessage = "$modeLabel started"
            )
        }

        val startTime = System.currentTimeMillis()
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.isRecording) {
                _state.update { it.copy(elapsedMs = System.currentTimeMillis() - startTime) }
                kotlinx.coroutines.delay(250L)
            }
        }

        recordJob?.cancel()
        recordJob = scope.launch {
            var totalDataBytes = 0L
            try {
                val projection: MediaProjection? = if (usePlaybackCapture && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Allow RecordingCaptureService to complete startForeground() before getMediaProjection()
                    kotlinx.coroutines.delay(250L)
                    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    mgr.getMediaProjection(resultCode!!, projectionData!!).also { activeProjection = it }
                } else null

                val raf = RandomAccessFile(tempFile, "rw")
                raf.setLength(0L)
                raf.write(DubstepSynthLibrary.buildWavHeader(0, sampleRate, channels = 1, bitsPerSample = 16))

                if (projection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .build()
                    val format = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                    val minBuf = AudioRecord.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    ).coerceAtLeast(chunkSamples * 2)

                    val cap = AudioRecord.Builder()
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(minBuf * 2)
                        .setAudioPlaybackCaptureConfig(config)
                        .build()
                    playbackRecord = cap
                    cap.startRecording()

                    val deckBuf = ShortArray(chunkSamples)
                    val outBytes = ByteArray(chunkSamples * 2)
                    val bb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)

                    while (isActive && _state.value.isRecording) {
                        val read = cap.read(deckBuf, 0, deckBuf.size)
                        if (read > 0) {
                            val micSnap = if (_state.value.isMicEnabled) latestMicBuffer else null
                            bb.clear()
                            for (i in 0 until read) {
                                val micSample = if (micSnap != null && i < micSnap.size) micSnap[i] else 0.toShort()
                                val mixed = MixerMath.softMixPcm16(deckBuf[i], micSample, 1.0f)
                                bb.putShort(mixed)
                            }
                            raf.write(outBytes, 0, read * 2)
                            totalDataBytes += read * 2L
                        }
                    }
                    runCatching { cap.stop() }
                    runCatching { cap.release() }
                    playbackRecord = null
                } else {
                    // Mic-only fallback recording
                    val outBytes = ByteArray(chunkSamples * 2)
                    val bb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
                    while (isActive && _state.value.isRecording) {
                        val micSnap = latestMicBuffer
                        bb.clear()
                        for (i in micSnap.indices) bb.putShort(micSnap[i])
                        raf.write(outBytes, 0, micSnap.size * 2)
                        totalDataBytes += micSnap.size * 2L
                        kotlinx.coroutines.delay(42L)
                    }
                }

                // Patch WAV header sizes
                raf.seek(0L)
                raf.write(
                    DubstepSynthLibrary.buildWavHeader(
                        totalDataBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        sampleRate,
                        channels = 1,
                        bitsPerSample = 16
                    )
                )
                raf.close()

                val exported = exportWavToMediaStore(tempFile)
                if (exported != null) {
                    _state.update {
                        it.copy(
                            lastExportUri = exported.first,
                            lastExportName = exported.second,
                            statusMessage = "Exported: ${exported.second}"
                        )
                    }
                } else {
                    _state.update { it.copy(statusMessage = "Export failed") }
                }
            } catch (err: Exception) {
                _state.update { it.copy(statusMessage = "Record error: ${err.localizedMessage}") }
            } finally {
                stopCaptureServiceAndProjection()
                _state.update { it.copy(isRecording = false, captureModeLabel = "IDLE") }
            }
        }
    }

    fun stopRecording() {
        _state.update { it.copy(isRecording = false) }
        timerJob?.cancel()
    }

    private suspend fun exportWavToMediaStore(sourceFile: File): Pair<Uri, String>? =
        withContext(Dispatchers.IO) {
            if (!sourceFile.exists() || sourceFile.length() <= 44L) return@withContext null
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "AE_Mix_$stamp.wav"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AE Media Player/Mixes")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri to fileName
            } else {
                val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Mixes").apply { mkdirs() }
                val dest = File(outDir, fileName)
                sourceFile.copyTo(dest, overwrite = true)
                Uri.fromFile(dest) to fileName
            }
        }

    private fun stopCaptureServiceAndProjection() {
        runCatching { activeProjection?.stop() }
        activeProjection = null
        runCatching { context.stopService(Intent(context, RecordingCaptureService::class.java)) }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun release() {
        stopRecording()
        stopMic()
        stopCaptureServiceAndProjection()
    }
}
