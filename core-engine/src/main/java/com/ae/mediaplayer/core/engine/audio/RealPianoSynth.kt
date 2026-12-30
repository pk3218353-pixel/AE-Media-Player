package com.ae.mediaplayer.core.engine.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class PianoSoundType(val label: String, val accentHex: Long) {
    GRAND("Concert Grand", 0xFF38BDF8),
    BRIGHT_PIANO("Bright Grand", 0xFF60A5FA),
    STRING_PIANO("String Piano", 0xFF2DD4BF),
    UPRIGHT("Warm Upright", 0xFFEA580C),
    FELT("Mellow Felt", 0xFFA78BFA),
    ELECTRIC("Warm Rhodes", 0xFFF59E0B)
}

/**
 * Physically-inspired polyphonic acoustic piano synthesizer (100% pure Kotlin DSP).
 *
 * Improvements over basic additive synthesis:
 * - **String inharmonicity** (f_k = k * f0 * sqrt(1 + B * k^2)) for genuine steel-string bell character
 * - **Unison triple-string detuning** for natural acoustic grand warmth & bloom
 * - **Soft wool-felt hammer transient** (short low-pass noise thump on key strike)
 * - **Frequency-dependent harmonic decay** (high partials fade quickly; bass rings longer)
 * - **Smooth zipper-free pitch bend** & **fixed-headroom soft limiting** (zero sustain distortion!)
 * - **Zero-click voice stealing** when gliding rapidly across keys
 */
class RealPianoSynth(
    private val sampleRate: Int = DEFAULT_SAMPLE_RATE
) {
    private enum class EnvStage { ATTACK, HOLD, RELEASE, DONE }

    private class Voice(
        val id: Long,
        val pointerId: Int,
        val baseFreqHz: Double,
        val hammerSeed: Int,
        @Volatile var targetBendSemitones: Double = 0.0,
        var smoothBendSemitones: Double = 0.0,
        @Volatile var stage: EnvStage = EnvStage.ATTACK,
        @Volatile var env: Double = 0.0,
        var ageSamples: Long = 0L,
        var phaseMain: Double = 0.0,
        var phaseLeft: Double = 0.0,
        var phaseRight: Double = 0.0,
        var phaseStrA: Double = 0.0,
        var phaseStrB: Double = 0.0,
        var hammerLp: Double = 0.0,
        val hammerRng: Random = Random(hammerSeed)
    )

    private val allVoices = ConcurrentHashMap<Long, Voice>()
    private val activePointerVoiceId = ConcurrentHashMap<Int, Long>()
    private var nextVoiceId = 1L

    private var audioTrack: AudioTrack? = null
    private var renderThread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    var sustainPedal: Boolean = false

    @Volatile
    var soundType: PianoSoundType = PianoSoundType.GRAND

    @Volatile
    var globalPitchBendSemitones: Double = 0.0

    private var smoothGlobalBend: Double = 0.0

    fun start() {
        if (running) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)
        // Generous low-latency buffer eliminates buffer underrun crackles on chords
        val bufSize = (minBuf * 3).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        }.getOrNull() ?: return

        audioTrack = track
        running = true
        track.play()

        renderThread = Thread {
            val chunk = ShortArray(256)
            while (running) {
                renderChunk(chunk)
                if (running) {
                    track.write(chunk, 0, chunk.size)
                }
            }
        }.apply {
            name = "AeRealPianoAudio"
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun noteOn(pointerId: Int, midiNote: Int) {
        // Release any previous voice on this pointer smoothly (prevents click on glide!)
        activePointerVoiceId[pointerId]?.let { oldId ->
            allVoices[oldId]?.stage = EnvStage.RELEASE
        }
        // Cap max active voices gently to keep CPU silky smooth
        if (allVoices.size >= MAX_VOICES) {
            val oldest = allVoices.entries.minByOrNull { it.value.ageSamples.inv() }
            oldest?.value?.stage = EnvStage.RELEASE
        }
        val vid = nextVoiceId++
        val freq = midiToFreq(midiNote)
        allVoices[vid] = Voice(
            id = vid,
            pointerId = pointerId,
            baseFreqHz = freq,
            hammerSeed = (vid.toInt() * 7919) xor midiNote
        )
        activePointerVoiceId[pointerId] = vid
    }

    fun updatePitchBend(pointerId: Int, semitones: Double) {
        val vid = activePointerVoiceId[pointerId] ?: return
        allVoices[vid]?.targetBendSemitones = semitones.coerceIn(-3.0, 3.0)
    }

    fun noteOff(pointerId: Int) {
        val vid = activePointerVoiceId.remove(pointerId) ?: return
        allVoices[vid]?.stage = EnvStage.RELEASE
    }

    fun releaseAll() {
        activePointerVoiceId.clear()
        allVoices.values.forEach { it.stage = EnvStage.RELEASE }
    }

    fun renderChunk(out: ShortArray) {
        val mode = soundType
        val isStringPiano = (mode == PianoSoundType.STRING_PIANO)
        val attackSec = when (mode) {
            PianoSoundType.FELT -> 0.014
            PianoSoundType.BRIGHT_PIANO -> 0.004
            PianoSoundType.ELECTRIC -> 0.006
            else -> 0.0055
        }
        val relBaseSec = when (mode) {
            PianoSoundType.FELT -> if (sustainPedal) 2.2 else 0.72
            PianoSoundType.STRING_PIANO -> if (sustainPedal) 2.3 else 0.85
            PianoSoundType.ELECTRIC -> if (sustainPedal) 1.9 else 0.45
            else -> if (sustainPedal) 2.0 else 0.50
        }
        val attackStep = 1.0 / (sampleRate * attackSec)
        val releaseDecay = exp(-1.0 / (sampleRate * relBaseSec))

        // Inharmonicity stiffness coefficient B (higher = brighter bell stretch)
        val stiffnessB = when (mode) {
            PianoSoundType.BRIGHT_PIANO -> 0.00042
            PianoSoundType.UPRIGHT -> 0.00058
            PianoSoundType.FELT -> 0.00014
            else -> 0.00028
        }
        // Unison triple-string detuning in Hz (gives real acoustic grand bloom)
        val unisonDetuneHz = when (mode) {
            PianoSoundType.UPRIGHT -> 0.95
            PianoSoundType.BRIGHT_PIANO -> 0.55
            PianoSoundType.FELT -> 0.45
            PianoSoundType.ELECTRIC -> 0.0
            else -> 0.62
        }
        // Fixed safe gain per voice — ZERO abrupt gain-stepping distortion!
        val voiceGain = 0.22

        for (i in out.indices) {
            // Smooth global pitch wheel to avoid zipper noise
            smoothGlobalBend += 0.006 * (globalPitchBendSemitones - smoothGlobalBend)
            var mix = 0.0

            val iter = allVoices.entries.iterator()
            while (iter.hasNext()) {
                val v = iter.next().value
                v.smoothBendSemitones += 0.006 * (v.targetBendSemitones - v.smoothBendSemitones)
                val totalBend = (v.smoothBendSemitones + smoothGlobalBend).coerceIn(-4.0, 4.0)
                val f0 = v.baseFreqHz * 2.0.pow(totalBend / 12.0)

                val ageSec = v.ageSamples.toDouble() / sampleRate
                // Frequency-dependent decay: deep bass strings ring longer than high treble strings
                val pitchDecayScale = (f0 / 261.63).pow(0.32).coerceIn(0.65, 2.2)
                val baseDecayRate = when (mode) {
                    PianoSoundType.FELT -> 1.15
                    PianoSoundType.ELECTRIC -> 1.35
                    PianoSoundType.UPRIGHT -> 1.65
                    else -> 1.25
                }
                val holdDecay = exp(-1.0 / (sampleRate * (if (sustainPedal) 4.4 else 2.8) / pitchDecayScale))

                // Advance unison triple-string phases
                v.phaseMain += f0 / sampleRate
                if (v.phaseMain >= 1.0) v.phaseMain -= 1.0
                v.phaseLeft += (f0 - unisonDetuneHz) / sampleRate
                if (v.phaseLeft >= 1.0) v.phaseLeft -= 1.0
                v.phaseRight += (f0 + unisonDetuneHz) / sampleRate
                if (v.phaseRight >= 1.0) v.phaseRight -= 1.0

                val p0 = v.phaseMain * 2.0 * PI
                val pL = v.phaseLeft * 2.0 * PI
                val pR = v.phaseRight * 2.0 * PI

                // Harmonic decay envelopes (upper partials die much faster than fundamental!)
                val d1 = exp(-ageSec * baseDecayRate * pitchDecayScale * 0.65)
                val d2 = exp(-ageSec * baseDecayRate * pitchDecayScale * 1.45)
                val d3 = exp(-ageSec * baseDecayRate * pitchDecayScale * 2.55)
                val d4 = exp(-ageSec * baseDecayRate * pitchDecayScale * 3.9)
                val d5 = exp(-ageSec * baseDecayRate * pitchDecayScale * 5.6)

                // Inharmonic partial multipliers for genuine steel piano strings
                val k2 = 2.0 * sqrt(1.0 + stiffnessB * 4.0)
                val k3 = 3.0 * sqrt(1.0 + stiffnessB * 9.0)
                val k4 = 4.0 * sqrt(1.0 + stiffnessB * 16.0)
                val k5 = 5.0 * sqrt(1.0 + stiffnessB * 25.0)

                val unisonFundamental = if (unisonDetuneHz > 0.0) {
                    (sin(p0) * 0.44 + sin(pL) * 0.28 + sin(pR) * 0.28)
                } else {
                    sin(p0)
                }

                // Soft wooden wool-felt hammer transient (~6ms filtered thump)
                val hammerEnv = if (ageSec < 0.025) exp(-ageSec * 190.0) else 0.0
                val hammerNoise = if (hammerEnv > 0.01) {
                    val white = v.hammerRng.nextDouble() * 2.0 - 1.0
                    val lpCut = when (mode) {
                        PianoSoundType.BRIGHT_PIANO -> 0.28
                        PianoSoundType.FELT -> 0.07
                        else -> 0.16
                    }
                    v.hammerLp += lpCut * (white - v.hammerLp)
                    v.hammerLp * hammerEnv * when (mode) {
                        PianoSoundType.FELT -> 0.18
                        PianoSoundType.BRIGHT_PIANO -> 0.28
                        PianoSoundType.ELECTRIC -> 0.06
                        else -> 0.22
                    }
                } else 0.0

                val pianoCore: Double = when (mode) {
                    PianoSoundType.GRAND, PianoSoundType.STRING_PIANO -> {
                        unisonFundamental * 0.56 * d1 +
                            sin(p0 * k2) * 0.23 * d2 +
                            sin(p0 * k3) * 0.11 * d3 +
                            sin(p0 * k4) * 0.055 * d4 +
                            sin(p0 * k5) * 0.025 * d5 +
                            hammerNoise
                    }
                    PianoSoundType.BRIGHT_PIANO -> {
                        unisonFundamental * 0.46 * d1 +
                            sin(p0 * k2) * 0.27 * d2 +
                            sin(p0 * k3) * 0.16 * d3 +
                            sin(p0 * k4) * 0.09 * d4 +
                            sin(p0 * k5) * 0.05 * d5 +
                            hammerNoise
                    }
                    PianoSoundType.UPRIGHT -> {
                        unisonFundamental * 0.50 * d1 +
                            sin(p0 * k2) * 0.24 * d2 +
                            sin(p0 * k3) * 0.13 * d3 +
                            sin(p0 * k4) * 0.06 * d4 +
                            hammerNoise * 1.15
                    }
                    PianoSoundType.FELT -> {
                        // Intimate, velvety felt piano: pure warm fundamental + whisper 2nd harmonic
                        unisonFundamental * 0.72 * d1 +
                            sin(p0 * k2) * 0.14 * d2 +
                            sin(p0 * k3) * 0.03 * d3 +
                            hammerNoise
                    }
                    PianoSoundType.ELECTRIC -> {
                        // Clean warm Rhodes tine (zero distortion/buzz)
                        val trem = 0.88 + 0.12 * sin(2.0 * PI * 4.2 * ageSec)
                        val tine = sin(p0 * 4.0) * exp(-ageSec * 12.0) * 0.14
                        (sin(p0) * 0.68 * d1 + sin(p0 * 2.0) * 0.16 * d2 + tine) * trem
                    }
                }

                // Lush bowed acoustic string ensemble layer for STRING_PIANO (soft swell + gentle vibrato!)
                val sample = if (isStringPiano) {
                    val vib = 1.0 + 0.004 * sin(2.0 * PI * 5.1 * ageSec)
                    v.phaseStrA += (f0 * 0.9965 * vib) / sampleRate
                    v.phaseStrB += (f0 * 1.0038 * vib) / sampleRate
                    if (v.phaseStrA >= 1.0) v.phaseStrA -= 1.0
                    if (v.phaseStrB >= 1.0) v.phaseStrB -= 1.0
                    val sA = v.phaseStrA * 2.0 * PI
                    val sB = v.phaseStrB * 2.0 * PI
                    // Slow natural bow attack (120ms) with warm rounded orchestral harmonics (NOT harsh saw!)
                    val bowEnv = (1.0 - exp(-ageSec * 6.5)) * exp(-ageSec * 0.35)
                    val ensemble = (
                        sin(sA) * 0.36 + sin(sB) * 0.36 +
                            sin(sA * 2.0) * 0.12 + sin(sB * 2.0) * 0.12 +
                            sin(sA * 3.0) * 0.04
                        ) * bowEnv * 0.48
                    pianoCore * 0.78 + ensemble
                } else {
                    pianoCore
                }

                when (v.stage) {
                    EnvStage.ATTACK -> {
                        v.env += attackStep
                        if (v.env >= 1.0) {
                            v.env = 1.0
                            v.stage = EnvStage.HOLD
                        }
                    }
                    EnvStage.HOLD -> {
                        v.env *= holdDecay
                        if (v.env < 0.002) v.stage = EnvStage.DONE
                    }
                    EnvStage.RELEASE -> {
                        v.env *= releaseDecay
                        if (v.env < 0.0012) v.stage = EnvStage.DONE
                    }
                    EnvStage.DONE -> Unit
                }

                mix += sample * v.env * voiceGain
                v.ageSamples++

                if (v.stage == EnvStage.DONE) {
                    allVoices.remove(v.id)
                }
            }

            // Transparent clean soft-knee limiter (NO distortion below 0.85 peak!)
            val clean = if (mix > 0.85) {
                0.85 + 0.15 * ((mix - 0.85) / (1.0 + (mix - 0.85)))
            } else if (mix < -0.85) {
                -0.85 + 0.15 * ((mix + 0.85) / (1.0 - (mix + 0.85)))
            } else {
                mix
            }
            out[i] = (clean.coerceIn(-0.99, 0.99) * 30_000.0).toInt().toShort()
        }
    }

    fun stop() {
        running = false
        allVoices.clear()
        activePointerVoiceId.clear()
        runCatching { renderThread?.join(250L) }
        renderThread = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE = 44_100
        private const val MAX_VOICES = 14

        fun midiToFreq(midiNote: Int): Double =
            440.0 * 2.0.pow((midiNote - 69) / 12.0)
    }
}
