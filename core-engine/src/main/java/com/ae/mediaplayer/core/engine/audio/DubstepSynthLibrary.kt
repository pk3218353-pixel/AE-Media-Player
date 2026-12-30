package com.ae.mediaplayer.core.engine.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

data class DubstepSound(
    val id: String,
    val name: String,
    val tag: String,
    val durationMs: Long,
    val accentHex: Long,
    val filePath: String = ""
) {
    fun toMediaItem(): AeMediaItem = AeMediaItem(
        id = "dubstep_$id",
        title = name,
        artist = "AE Dubstep Synth ($tag)",
        album = "Built-in FX Library",
        uriString = Uri.fromFile(File(filePath)).toString(),
        mimeType = "audio/wav",
        type = AeMediaType.AUDIO,
        durationMs = durationMs,
        folderName = "Dubstep FX"
    )
}

/**
 * 100% open-source procedural DSP Dubstep sound & loop library.
 * Synthesizes punchy royalty-free 44.1kHz 16-bit WAV clips locally on first use:
 * - Zero external downloads, zero proprietary assets, tiny APK footprint.
 * - Playable instantly as one-shot FX pads via [SoundPool] OR loaded into any DJ deck (A–D).
 */
@Singleton
class DubstepSynthLibrary @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val sampleRate = 44_100
    private var soundPool: SoundPool? = null
    private val loadedIds = ConcurrentHashMap<String, Int>()

    @Volatile
    private var cachedSounds: List<DubstepSound>? = null

    suspend fun ensureGenerated(): List<DubstepSound> = withContext(Dispatchers.IO) {
        cachedSounds?.let { return@withContext it }

        val dir = File(context.cacheDir, "dubstep_fx").apply { mkdirs() }
        val specs = listOf(
            DubstepSound("wobble_140", "Wobble Bass", "140 BPM", 3428L, 0xFF38BDF8),
            DubstepSound("sub_drop", "Sub Drop", "FX", 2400L, 0xFF818CF8),
            DubstepSound("riser", "Riser Sweep", "FX", 3000L, 0xFF34D399),
            DubstepSound("airhorn", "Laser Horn", "HIT", 1100L, 0xFFFBBF24),
            DubstepSound("drums_140", "Half-Time Drums", "140 BPM", 3428L, 0xFFFB7185),
            DubstepSound("growl_stab", "Growl Stab", "HIT", 900L, 0xFFA78BFA),
            DubstepSound("reese_drone", "Reese Drone", "LOOP", 3200L, 0xFF22D3EE),
            DubstepSound("vinyl_brake", "Vinyl Brake", "FX", 1600L, 0xFFF97316)
        )

        val generated = specs.map { spec ->
            val outFile = File(dir, "${spec.id}.wav")
            if (!outFile.exists() || outFile.length() < 100L) {
                val pcm = synthesize(spec.id, (spec.durationMs * sampleRate / 1000L).toInt())
                writeWavFile(outFile, pcm, sampleRate)
            }
            spec.copy(filePath = outFile.absolutePath)
        }

        ensureSoundPool()
        generated.forEach { sound ->
            if (!loadedIds.containsKey(sound.id)) {
                soundPool?.load(sound.filePath, 1)?.let { sid ->
                    loadedIds[sound.id] = sid
                }
            }
        }

        cachedSounds = generated
        generated
    }

    fun triggerPad(soundId: String, volume: Float = 0.9f) {
        val sid = loadedIds[soundId] ?: return
        val v = volume.coerceIn(0f, 1f)
        soundPool?.play(sid, v, v, 1, 0, 1.0f)
    }

    private fun ensureSoundPool() {
        if (soundPool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
    }

    private fun synthesize(id: String, numSamples: Int): ShortArray {
        val out = ShortArray(numSamples)
        val rng = Random(id.hashCode())
        var phase = 0.0
        var phase2 = 0.0
        var lpState = 0.0
        var lpState2 = 0.0

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val progress = i.toDouble() / numSamples.coerceAtLeast(1)
            val sample: Double = when (id) {
                "wobble_140" -> {
                    // 140 BPM wobble LFO switching from quarter-notes -> eighth -> triplet -> 16th
                    val lfoRate = when {
                        progress < 0.25 -> 2.33
                        progress < 0.5 -> 4.66
                        progress < 0.75 -> 7.0
                        else -> 9.33
                    }
                    val lfo = 0.5 + 0.5 * sin(2.0 * PI * lfoRate * t)
                    val baseFreq = if (progress < 0.5) 55.0 else 49.0
                    phase += baseFreq / sampleRate
                    phase2 += (baseFreq * 1.007) / sampleRate
                    val saw = ((phase % 1.0) * 2.0 - 1.0) * 0.55 + ((phase2 % 1.0) * 2.0 - 1.0) * 0.45
                    val sub = sin(2.0 * PI * baseFreq * t) * 0.55
                    val cutoff = 0.03 + 0.36 * lfo * lfo
                    lpState += cutoff * (saw - lpState)
                    lpState2 += cutoff * (lpState - lpState2)
                    tanh((lpState2 * 2.1 + sub) * 1.2) * edgeEnvelope(progress, 0.02, 0.03)
                }
                "sub_drop" -> {
                    val freq = 34.0 + 145.0 * exp(-t * 3.1)
                    phase += freq / sampleRate
                    val env = exp(-t * 0.95) * (1.0 - exp(-t * 90.0))
                    tanh(sin(2.0 * PI * phase) * 1.6) * env
                }
                "riser" -> {
                    val freq = 140.0 + 1550.0 * progress * progress
                    phase += freq / sampleRate
                    val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.35
                    val cutoff = 0.02 + 0.55 * progress
                    lpState += cutoff * (noise - lpState)
                    val tone = sin(2.0 * PI * phase) * 0.45
                    val env = progress * (1.0 - progress * progress * 0.15)
                    tanh((lpState + tone) * 1.5) * env * edgeEnvelope(progress, 0.04, 0.06)
                }
                "airhorn" -> {
                    val env = exp(-t * 1.9) * (1.0 - exp(-t * 140.0))
                    val f1 = 466.0 + 4.0 * sin(2.0 * PI * 9.0 * t)
                    val f2 = 622.0
                    val f3 = 932.0
                    val s = (sawOsc(f1 * t) + sawOsc(f2 * t) * 0.65 + sawOsc(f3 * t) * 0.45) * 0.45
                    tanh(s * 2.0) * env
                }
                "drums_140" -> {
                    // 2 bars of 140 BPM half-time dubstep beat (kick on 1, snare on 3)
                    val barSec = 60.0 / 140.0 * 4.0
                    val posInBar = t % barSec
                    val beat = posInBar / (barSec / 4.0) // 0..4
                    var kick = 0.0
                    val kickT = when {
                        beat < 1.0 -> posInBar
                        beat in 2.75..3.5 -> (beat - 2.75) * (barSec / 4.0)
                        else -> -1.0
                    }
                    if (kickT >= 0.0) {
                        val kf = 46.0 + 130.0 * exp(-kickT * 28.0)
                        kick = sin(2.0 * PI * kf * kickT) * exp(-kickT * 9.0) * 0.95
                    }
                    var snare = 0.0
                    val snareT = if (beat in 2.0..2.8) (beat - 2.0) * (barSec / 4.0) else -1.0
                    if (snareT >= 0.0) {
                        val body = sin(2.0 * PI * 195.0 * snareT) * exp(-snareT * 18.0)
                        val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-snareT * 13.0)
                        snare = (body * 0.55 + noise * 0.65) * 0.95
                    }
                    val hatPos = (beat * 2.0) % 1.0
                    val hatT = hatPos * (barSec / 8.0)
                    val hat = (rng.nextDouble() * 2.0 - 1.0) * exp(-hatT * 65.0) * 0.22
                    tanh((kick + snare + hat) * 1.25)
                }
                "growl_stab" -> {
                    val env = exp(-t * 3.8) * (1.0 - exp(-t * 160.0))
                    val mod = sin(2.0 * PI * 110.0 * t) * (3.8 * env + 1.1)
                    val carrier = sin(2.0 * PI * 55.0 * t + mod + 1.4 * sin(2.0 * PI * 27.5 * t))
                    val grit = tanh(carrier * 2.6)
                    val sub = sin(2.0 * PI * 55.0 * t) * 0.45
                    (grit * 0.72 + sub) * env
                }
                "reese_drone" -> {
                    val f = 55.0
                    val detune = 0.992
                    phase += f / sampleRate
                    phase2 += (f * detune) / sampleRate
                    val s = (sawOsc(phase) + sawOsc(phase2) + sawOsc(phase * 1.005)) / 3.0
                    val mod = 0.14 + 0.16 * (0.5 + 0.5 * sin(2.0 * PI * 0.8 * t))
                    lpState += mod * (s - lpState)
                    tanh(lpState * 2.2) * edgeEnvelope(progress, 0.05, 0.06)
                }
                "vinyl_brake" -> {
                    val speed = (1.0 - progress).coerceAtLeast(0.0)
                    val freq = 38.0 + 340.0 * speed * speed
                    phase += freq / sampleRate
                    val s = sawOsc(phase) * 0.55 + sin(2.0 * PI * phase * 0.5) * 0.5
                    lpState += (0.04 + 0.25 * speed) * (s - lpState)
                    tanh(lpState * 1.6) * (0.15 + 0.85 * speed)
                }
                else -> 0.0
            }
            out[i] = (sample * 29_000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun sawOsc(phase: Double): Double = ((phase % 1.0) * 2.0 - 1.0)

    private fun edgeEnvelope(progress: Double, fadeIn: Double, fadeOut: Double): Double {
        val inGain = if (progress < fadeIn) (progress / fadeIn) else 1.0
        val outGain = if (progress > 1.0 - fadeOut) ((1.0 - progress) / fadeOut) else 1.0
        return (inGain * outGain).coerceIn(0.0, 1.0)
    }

    fun release() {
        soundPool?.release()
        soundPool = null
        loadedIds.clear()
    }

    companion object {
        fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
            val dataSize = pcm.size * 2
            val header = buildWavHeader(dataSize, sampleRate, channels = 1, bitsPerSample = 16)
            FileOutputStream(file).use { fos ->
                fos.write(header)
                val bb = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
                pcm.forEach { bb.putShort(it) }
                fos.write(bb.array())
            }
        }

        fun buildWavHeader(
            dataLengthBytes: Int,
            sampleRate: Int,
            channels: Int,
            bitsPerSample: Int
        ): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val totalDataLen = dataLengthBytes + 36
            val out = ByteArrayOutputStream(44)
            out.write("RIFF".toByteArray(Charsets.US_ASCII))
            out.write(intLE(totalDataLen))
            out.write("WAVE".toByteArray(Charsets.US_ASCII))
            out.write("fmt ".toByteArray(Charsets.US_ASCII))
            out.write(intLE(16))
            out.write(shortLE(1)) // PCM
            out.write(shortLE(channels))
            out.write(intLE(sampleRate))
            out.write(intLE(byteRate))
            out.write(shortLE(blockAlign))
            out.write(shortLE(bitsPerSample))
            out.write("data".toByteArray(Charsets.US_ASCII))
            out.write(intLE(dataLengthBytes))
            return out.toByteArray()
        }

        private fun intLE(v: Int): ByteArray =
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        private fun shortLE(v: Int): ByteArray =
            ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()
    }
}
