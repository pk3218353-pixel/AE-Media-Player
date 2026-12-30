package com.ae.mediaplayer.core.engine.audio

import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class DubstepEngineType(
    val label: String,
    val accentHex: Long,
    val usesPitch: Boolean = true,
    val usesLfo: Boolean = true
) {
    WOBBLE("Wobble Bass", 0xFFEA580C, usesPitch = true, usesLfo = true),
    GROWL("Growl Stab", 0xFFA855F7, usesPitch = true, usesLfo = true),
    REESE("Reese Drone", 0xFF0D9488, usesPitch = true, usesLfo = true),
    SUB_DROP("Sub Drop", 0xFF2563EB, usesPitch = true, usesLfo = false),
    RISER("Riser Sweep", 0xFF10B981, usesPitch = true, usesLfo = false),
    HORN("Laser Horn", 0xFFF59E0B, usesPitch = true, usesLfo = false),
    DRUMS("Half-Time Drums", 0xFFEF4444, usesPitch = false, usesLfo = false),
    RIDDIM_BEAT("Riddim Beat", 0xFFF97316, usesPitch = false, usesLfo = false),
    TRAP_ROLLS("Trap Hat Rolls", 0xFFEC4899, usesPitch = false, usesLfo = false),
    DNB_BREAK("DnB Break", 0xFF06B6D4, usesPitch = false, usesLfo = false),
    TRIBAL_PERC("Tribal Dub Perc", 0xFF84CC16, usesPitch = false, usesLfo = false),
    HEAVY_DROP("Heavy Drop Drums", 0xFFE11D48, usesPitch = false, usesLfo = false),
    BRAKE("Vinyl Brake", 0xFF38BDF8, usesPitch = true, usesLfo = false)
}

enum class DubstepLfoRate(val label: String, val cyclesPerBeat: Double) {
    QUARTER("1/4", 1.0),
    EIGHTH("1/8", 2.0),
    TRIPLET("1/8T", 3.0),
    SIXTEENTH("1/16", 4.0),
    THIRTY_SECOND("1/32", 8.0)
}

enum class DubstepRootNote(val label: String, val freqHz: Double) {
    C1("C1", 32.70),
    D1("D1", 36.71),
    E1("E1", 41.20),
    F1("F1", 43.65),
    G1("G1", 49.00),
    A1("A1", 55.00),
    B1("B1", 61.74),
    C2("C2", 65.41)
}

data class DubstepPatch(
    val engine: DubstepEngineType = DubstepEngineType.WOBBLE,
    val bpm: Int = 140,
    val bars: Int = 2,
    val rootNote: DubstepRootNote = DubstepRootNote.A1,
    val lfoRate: DubstepLfoRate = DubstepLfoRate.EIGHTH,
    val filterCutoff: Float = 0.65f,
    val gritDrive: Float = 0.55f,
    val subLevel: Float = 0.65f,
    val echoAmount: Float = 0.25f
) {
    val durationSec: Double
        get() = (60.0 / bpm.coerceIn(80, 180)) * 4.0 * bars.coerceIn(1, 8)

    val durationMs: Long
        get() = (durationSec * 1000.0).toLong()

    fun displayTitle(): String =
        "${engine.label} (${rootNote.label} ${bpm}BPM)"

    companion object {
        fun random(rng: Random = Random.Default): DubstepPatch = DubstepPatch(
            engine = DubstepEngineType.entries.random(rng),
            bpm = listOf(128, 134, 140, 145, 150, 160, 174).random(rng),
            bars = listOf(1, 2, 4).random(rng),
            rootNote = DubstepRootNote.entries.random(rng),
            lfoRate = DubstepLfoRate.entries.random(rng),
            filterCutoff = (0.35f + rng.nextFloat() * 0.6f),
            gritDrive = (0.25f + rng.nextFloat() * 0.7f),
            subLevel = (0.35f + rng.nextFloat() * 0.65f),
            echoAmount = rng.nextFloat() * 0.55f
        )
    }
}

/**
 * 100% open-source, pure-Kotlin procedural Dubstep synthesizer.
 * Zero external samples, zero proprietary repos, zero copyright obligations.
 */
object DubstepSynthEngine {
    const val SAMPLE_RATE = 44_100

    fun synthesizePcm(patch: DubstepPatch, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val safeBpm = patch.bpm.coerceIn(80, 180)
        val safeBars = patch.bars.coerceIn(1, 8)
        val baseDurationSec = (60.0 / safeBpm) * 4.0 * safeBars
        val numSamples = (baseDurationSec * sampleRate).toInt().coerceIn(sampleRate / 4, sampleRate * 25)
        val raw = DoubleArray(numSamples)

        val rootHz = patch.rootNote.freqHz
        val lfoHz = (safeBpm / 60.0) * patch.lfoRate.cyclesPerBeat
        val cutoffBase = 0.025 + patch.filterCutoff.coerceIn(0f, 1f) * 0.42
        val drive = 1.0 + patch.gritDrive.coerceIn(0f, 1f) * 3.8
        val subGain = patch.subLevel.coerceIn(0f, 1f) * 0.85
        val rng = Random(patch.engine.ordinal * 997 + safeBpm * 31 + patch.rootNote.ordinal * 13)

        var phase = 0.0
        var phase2 = 0.0
        var lp1 = 0.0
        var lp2 = 0.0
        val beatSec = 60.0 / safeBpm
        val barSec = beatSec * 4.0

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val progress = i.toDouble() / numSamples.coerceAtLeast(1)
            val lfo = 0.5 + 0.5 * sin(2.0 * PI * lfoHz * t)
            val subOsc = sin(2.0 * PI * rootHz * t)

            val s: Double = when (patch.engine) {
                DubstepEngineType.WOBBLE -> {
                    val f = if (progress < 0.75) rootHz else rootHz * 1.122 // subtle tense lift last bar
                    phase += f / sampleRate
                    phase2 += (f * 1.008) / sampleRate
                    val saw = saw(phase) * 0.55 + saw(phase2) * 0.45
                    val fc = (cutoffBase * (0.18 + 1.05 * lfo * lfo)).coerceIn(0.015, 0.85)
                    lp1 += fc * (saw - lp1)
                    lp2 += fc * (lp1 - lp2)
                    tanh((lp2 * 2.1 + subOsc * subGain) * drive * 0.65) * edgeEnv(progress, 0.01, 0.02)
                }
                DubstepEngineType.GROWL -> {
                    val noteStep = (t % barSec) / barSec
                    val stabT = (t % beatSec)
                    val env = exp(-stabT * (2.6 + (1.0 - patch.filterCutoff) * 2.0)) * (1.0 - exp(-stabT * 180.0))
                    val f = if (noteStep < 0.75) rootHz else rootHz * 1.189
                    val mod = sin(2.0 * PI * (f * 2.0) * t) * (1.5 + drive * 0.9) * (0.4 + 0.6 * lfo)
                    val carrier = sin(2.0 * PI * f * t + mod + 1.1 * sin(2.0 * PI * (f * 0.5) * t))
                    val grit = tanh(carrier * drive)
                    val fc = (cutoffBase * (0.35 + 0.7 * lfo)).coerceIn(0.02, 0.85)
                    lp1 += fc * (grit - lp1)
                    (lp1 * 0.78 + subOsc * subGain * 0.55) * (0.28 + 0.72 * env) * edgeEnv(progress, 0.01, 0.02)
                }
                DubstepEngineType.REESE -> {
                    phase += rootHz / sampleRate
                    phase2 += (rootHz * (0.986 - patch.gritDrive * 0.008)) / sampleRate
                    val detuned = (saw(phase) + saw(phase2) + saw(phase * 1.007)) / 3.0
                    val fc = (cutoffBase * (0.32 + 0.68 * lfo)).coerceIn(0.02, 0.78)
                    lp1 += fc * (detuned - lp1)
                    lp2 += fc * (lp1 - lp2)
                    tanh((lp2 * 2.0 + subOsc * subGain * 0.65) * drive * 0.58) * edgeEnv(progress, 0.03, 0.04)
                }
                DubstepEngineType.SUB_DROP -> {
                    val startHz = rootHz * (4.0 + patch.filterCutoff * 3.0)
                    val freq = rootHz + (startHz - rootHz) * exp(-t * (1.8 + (1.0 - patch.subLevel) * 2.0))
                    phase += freq / sampleRate
                    val env = exp(-t * 0.65) * (1.0 - exp(-t * 100.0))
                    val tone = sin(2.0 * PI * phase) + saw(phase) * (patch.gritDrive * 0.25)
                    tanh(tone * (1.0 + subGain) * drive * 0.5) * env * edgeEnv(progress, 0.005, 0.08)
                }
                DubstepEngineType.RISER -> {
                    val freq = rootHz * 2.0 + (rootHz * 26.0 * (0.4 + patch.filterCutoff)) * progress * progress
                    phase += freq / sampleRate
                    val noise = (rng.nextDouble() * 2.0 - 1.0) * (0.25 + patch.gritDrive * 0.35)
                    val fc = (0.02 + 0.65 * progress).coerceIn(0.015, 0.85)
                    lp1 += fc * (noise - lp1)
                    val sweep = sin(2.0 * PI * phase) * 0.45 + saw(phase * 0.5) * 0.2
                    val env = progress * (1.0 - progress * progress * 0.1)
                    tanh((lp1 + sweep + subOsc * subGain * 0.25) * drive * 0.55) * env * edgeEnv(progress, 0.02, 0.04)
                }
                DubstepEngineType.HORN -> {
                    val trig = (t % (beatSec * 2.0))
                    val env = exp(-trig * 2.2) * (1.0 - exp(-trig * 180.0))
                    val f1 = rootHz * 8.0 + 5.0 * sin(2.0 * PI * 9.0 * t)
                    val f2 = f1 * 1.334
                    val f3 = f1 * 2.0
                    val stack = (saw(f1 * t) + saw(f2 * t) * 0.65 + saw(f3 * t) * 0.45) * 0.45
                    val fc = (cutoffBase + 0.28).coerceIn(0.05, 0.9)
                    lp1 += fc * (stack - lp1)
                    tanh((lp1 + subOsc * subGain * 0.25) * drive * 0.72) * env
                }
                DubstepEngineType.DRUMS -> {
                    val posInBar = t % barSec
                    val beat = posInBar / beatSec // 0..4
                    var kick = 0.0
                    val kickT = when {
                        beat < 0.75 -> posInBar
                        beat in 2.75..3.5 -> (beat - 2.75) * beatSec
                        else -> -1.0
                    }
                    if (kickT >= 0.0) {
                        val kf = 42.0 + (125.0 + subGain * 45.0) * exp(-kickT * 28.0)
                        kick = sin(2.0 * PI * kf * kickT) * exp(-kickT * 8.5) * (0.85 + subGain * 0.35)
                    }
                    var snare = 0.0
                    val snareT = if (beat in 2.0..2.7) (beat - 2.0) * beatSec else -1.0
                    if (snareT >= 0.0) {
                        val body = sin(2.0 * PI * 195.0 * snareT) * exp(-snareT * 18.0)
                        val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-snareT * 12.0)
                        snare = (body * 0.52 + noise * (0.55 + patch.filterCutoff * 0.35)) * 0.92
                    }
                    val hatT = ((beat * 2.0) % 1.0) * (beatSec * 0.5)
                    val hat = (rng.nextDouble() * 2.0 - 1.0) * exp(-hatT * 62.0) * (0.12 + patch.filterCutoff * 0.2)
                    tanh((kick + snare + hat) * (0.95 + patch.gritDrive * 0.9))
                }
                DubstepEngineType.RIDDIM_BEAT -> {
                    val posInBar = t % barSec
                    val beat = posInBar / beatSec // 0..4
                    val beatT = posInBar % beatSec
                    // Stomping 4-on-floor riddim kick + clap on 2 & 4 + crisp metallic off-beat hat
                    val kickFreq = 46.0 + (135.0 + subGain * 40.0) * exp(-beatT * 30.0)
                    val kick = sin(2.0 * PI * kickFreq * beatT) * exp(-beatT * 9.5) * 0.95
                    val isClapBeat = (beat in 1.0..1.65) || (beat in 3.0..3.65)
                    val clap = if (isClapBeat) {
                        val n = (rng.nextDouble() * 2.0 - 1.0) * exp(-beatT * 16.0)
                        val snap = sin(2.0 * PI * 1150.0 * beatT) * exp(-beatT * 45.0)
                        (n * 0.72 + snap * 0.35) * (0.7 + patch.filterCutoff * 0.3)
                    } else 0.0
                    val offT = ((beat + 0.5) % 1.0) * beatSec
                    val hat = (rng.nextDouble() * 2.0 - 1.0) * exp(-offT * 52.0) * (0.18 + patch.filterCutoff * 0.22)
                    tanh((kick + clap + hat) * (0.9 + patch.gritDrive * 1.1))
                }
                DubstepEngineType.TRAP_ROLLS -> {
                    val posInBar = t % barSec
                    val beat = posInBar / beatSec // 0..4
                    // 808 sub kick hits on 0.0, 1.5, 2.75
                    val kickT = when {
                        beat < 0.9 -> posInBar
                        beat in 1.5..2.0 -> (beat - 1.5) * beatSec
                        beat in 2.75..3.5 -> (beat - 2.75) * beatSec
                        else -> -1.0
                    }
                    val kick = if (kickT >= 0.0) {
                        val f = 36.0 + 115.0 * exp(-kickT * 24.0)
                        sin(2.0 * PI * f * kickT) * exp(-kickT * 4.2) * (0.85 + subGain * 0.45)
                    } else 0.0
                    // Snare on beat 2.0 & 3.0 (half-time trap crack)
                    val snareT = if (beat in 2.0..2.5) (beat - 2.0) * beatSec else -1.0
                    val snare = if (snareT >= 0.0) {
                        (sin(2.0 * PI * 215.0 * snareT) * exp(-snareT * 22.0) * 0.5 +
                            (rng.nextDouble() * 2.0 - 1.0) * exp(-snareT * 14.0) * 0.72)
                    } else 0.0
                    // Fast triplet/32nd hat roll in beat 3.25..4.0!
                    val hatDiv = when {
                        beat >= 3.25 -> 8.0
                        beat in 1.25..1.75 -> 6.0
                        else -> 2.0
                    }
                    val hatT = ((beat * hatDiv) % 1.0) * (beatSec / hatDiv)
                    val hat = (rng.nextDouble() * 2.0 - 1.0) * exp(-hatT * 75.0) * (0.2 + patch.filterCutoff * 0.25)
                    tanh((kick + snare + hat) * (0.95 + patch.gritDrive * 0.85))
                }
                DubstepEngineType.DNB_BREAK -> {
                    val posInBar = t % barSec
                    val beat = posInBar / beatSec // 0..4 (2-step breakbeat)
                    val kickT = when {
                        beat < 0.5 -> posInBar
                        beat in 2.5..3.0 -> (beat - 2.5) * beatSec
                        else -> -1.0
                    }
                    val kick = if (kickT >= 0.0) {
                        val f = 52.0 + 145.0 * exp(-kickT * 32.0)
                        sin(2.0 * PI * f * kickT) * exp(-kickT * 10.5) * (0.88 + subGain * 0.3)
                    } else 0.0
                    val snareT = when {
                        beat in 1.0..1.45 -> (beat - 1.0) * beatSec
                        beat in 3.0..3.45 -> (beat - 3.0) * beatSec
                        beat in 3.75..4.0 -> (beat - 3.75) * beatSec
                        else -> -1.0
                    }
                    val snare = if (snareT >= 0.0) {
                        (sin(2.0 * PI * 240.0 * snareT) * exp(-snareT * 24.0) * 0.45 +
                            (rng.nextDouble() * 2.0 - 1.0) * exp(-snareT * 17.0) * 0.68)
                    } else 0.0
                    val hatT = ((beat * 4.0) % 1.0) * (beatSec * 0.25)
                    val hat = (rng.nextDouble() * 2.0 - 1.0) * exp(-hatT * 70.0) * (0.16 + patch.filterCutoff * 0.2)
                    tanh((kick + snare + hat) * (1.0 + patch.gritDrive * 0.9))
                }
                DubstepEngineType.TRIBAL_PERC -> {
                    val posInBar = t % barSec
                    val beat = posInBar / beatSec // 0..4
                    // Tuned dub tom groove
                    val step = (beat * 2.0).toInt() % 8
                    val stepT = ((beat * 2.0) % 1.0) * (beatSec * 0.5)
                    val tomFreq = when (step) {
                        0 -> 92.0
                        2 -> 130.0
                        3 -> 164.0
                        5 -> 110.0
                        6 -> 146.0
                        else -> 0.0
                    }
                    val tom = if (tomFreq > 0.0) {
                        val tf = tomFreq * (1.0 + 0.45 * exp(-stepT * 28.0))
                        sin(2.0 * PI * tf * stepT) * exp(-stepT * 11.0) * 0.8
                    } else 0.0
                    val rim = if (step == 1 || step == 4 || step == 7) {
                        sin(2.0 * PI * 860.0 * stepT) * exp(-stepT * 48.0) * 0.48
                    } else 0.0
                    val shakerT = ((beat * 4.0) % 1.0) * (beatSec * 0.25)
                    val shaker = (rng.nextDouble() * 2.0 - 1.0) * exp(-shakerT * 40.0) * (0.12 + patch.filterCutoff * 0.22)
                    val subHit = if (beat < 0.8) sin(2.0 * PI * 50.0 * posInBar) * exp(-posInBar * 7.0) * subGain * 0.65 else 0.0
                    tanh((tom + rim + shaker + subHit) * (0.95 + patch.gritDrive * 0.85))
                }
                DubstepEngineType.HEAVY_DROP -> {
                    val posInBar = t % barSec
                    val beat = posInBar / beatSec // 0..4
                    val kickT = when {
                        beat < 0.85 -> posInBar
                        beat in 2.75..3.35 -> (beat - 2.75) * beatSec
                        else -> -1.0
                    }
                    val kick = if (kickT >= 0.0) {
                        val kf = 36.0 + 180.0 * exp(-kickT * 34.0)
                        val body = sin(2.0 * PI * kf * kickT) * exp(-kickT * 6.5)
                        val click = (rng.nextDouble() * 2.0 - 1.0) * exp(-kickT * 90.0) * 0.45
                        (body * (1.0 + subGain * 0.4) + click) * 0.95
                    } else 0.0
                    val snareT = if (beat in 2.0..2.75) (beat - 2.0) * beatSec else -1.0
                    val snare = if (snareT >= 0.0) {
                        val punch = sin(2.0 * PI * 180.0 * snareT) * exp(-snareT * 16.0)
                        val crunch = sin(2.0 * PI * 360.0 * snareT) * exp(-snareT * 28.0) * 0.4
                        val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-snareT * 10.5)
                        (punch * 0.6 + crunch + noise * 0.85)
                    } else 0.0
                    val crash = if (t < 1.2) {
                        (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 2.6) * (0.35 + patch.filterCutoff * 0.25)
                    } else 0.0
                    tanh((kick + snare + crash) * (1.1 + patch.gritDrive * 1.4))
                }
                DubstepEngineType.BRAKE -> {
                    val speed = (1.0 - progress).coerceAtLeast(0.0)
                    val freq = (rootHz * 0.85) + (rootHz * 6.5) * speed * speed
                    phase += freq / sampleRate
                    val s = saw(phase) * 0.55 + sin(2.0 * PI * phase * 0.5) * 0.45
                    val fc = (cutoffBase * (0.2 + 0.8 * speed)).coerceIn(0.02, 0.85)
                    lp1 += fc * (s - lp1)
                    tanh((lp1 + subOsc * subGain * 0.45 * speed) * drive * 0.55) * (0.12 + 0.88 * speed)
                }
            }
            raw[i] = s
        }

        // Apply BPM-synced dotted-eighth feedback echo / delay
        val echo = patch.echoAmount.coerceIn(0f, 0.75f).toDouble()
        if (echo > 0.02) {
            val delaySamples = (beatSec * 0.75 * sampleRate).toInt().coerceIn(512, sampleRate * 2)
            for (i in delaySamples until numSamples) {
                raw[i] = raw[i] + raw[i - delaySamples] * echo * 0.62
            }
        }

        // Final soft-limit to 16-bit signed PCM
        val out = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val limited = tanh(raw[i] * 0.95)
            out[i] = (limited * 30_000.0).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    /**
     * Computes normalized peak amplitudes [0f..1f] across [buckets] columns for live Canvas rendering.
     */
    fun computeWaveformPeaks(pcm: ShortArray, buckets: Int = 96): FloatArray {
        val safeBuckets = buckets.coerceAtLeast(8)
        val peaks = FloatArray(safeBuckets)
        if (pcm.isEmpty()) return peaks
        val step = (pcm.size.toDouble() / safeBuckets).coerceAtLeast(1.0)
        for (b in 0 until safeBuckets) {
            val start = (b * step).toInt().coerceIn(0, pcm.lastIndex)
            val end = ((b + 1) * step).toInt().coerceIn(start + 1, pcm.size)
            var maxAbs = 0
            for (i in start until end) {
                val a = abs(pcm[i].toInt())
                if (a > maxAbs) maxAbs = a
            }
            peaks[b] = (maxAbs / 32768f).coerceIn(0f, 1f)
        }
        return peaks
    }

    suspend fun writeTempPatchWav(context: Context, patch: DubstepPatch, pcm: ShortArray): Pair<File, AeMediaItem> =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "dubstep_gen").apply { mkdirs() }
            val safeName = patch.engine.name.lowercase(Locale.US)
            val file = File(dir, "gen_${safeName}_${patch.bpm}_${patch.rootNote.label}.wav")
            DubstepSynthLibrary.writeWavFile(file, pcm, SAMPLE_RATE)
            val item = AeMediaItem(
                id = "gen_${safeName}_${System.currentTimeMillis()}",
                title = patch.displayTitle(),
                artist = "AE Dubstep Generator",
                album = "Custom Synth Patches",
                uriString = Uri.fromFile(file).toString(),
                mimeType = "audio/wav",
                type = AeMediaType.AUDIO,
                durationMs = patch.durationMs,
                folderName = "Dubstep Gen"
            )
            file to item
        }

    suspend fun exportPatchToMediaStore(
        context: Context,
        patch: DubstepPatch,
        pcm: ShortArray
    ): Pair<Uri, String>? = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "AE_Dubstep_${patch.engine.name}_${patch.bpm}BPM_${patch.rootNote.label}_$stamp.wav"
        val tempFile = File(context.cacheDir, "dubstep_export_tmp.wav")
        DubstepSynthLibrary.writeWavFile(tempFile, pcm, SAMPLE_RATE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AE Media Player/Dubstep")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri to fileName
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Dubstep").apply { mkdirs() }
            val dest = File(dir, fileName)
            tempFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest) to fileName
        }
    }

    /**
     * Plays a PCM clip directly through [AudioTrack] for zero-latency live previewing.
     */
    fun buildPreviewTrack(pcm: ShortArray): AudioTrack {
        val byteCount = (pcm.size * 2).coerceAtLeast(4096)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(byteCount)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .apply {
                write(pcm, 0, pcm.size)
            }
    }

    private fun saw(phase: Double): Double = ((phase % 1.0) * 2.0 - 1.0)

    private fun edgeEnv(progress: Double, fadeIn: Double, fadeOut: Double): Double {
        val inG = if (progress < fadeIn) (progress / fadeIn) else 1.0
        val outG = if (progress > 1.0 - fadeOut) ((1.0 - progress) / fadeOut) else 1.0
        return (inG * outG).coerceIn(0.0, 1.0)
    }
}
