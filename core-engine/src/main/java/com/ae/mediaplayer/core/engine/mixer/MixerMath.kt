package com.ae.mediaplayer.core.engine.mixer

import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure equal-power crossfader, smooth transition, and PCM mix/meter math.
 */
object MixerMath {
    /**
     * Returns the crossfader gain multiplier [0f..1f] for a deck assigned to [side]
     * when the crossfader is at [crossfader] in [-1f (Left) .. 0f (Center) .. +1f (Right)].
     */
    fun crossfaderGain(crossfader: Float, side: CrossfaderSide): Float {
        if (side == CrossfaderSide.THRU) return 1f
        val x = crossfader.coerceIn(-1f, 1f)
        val theta = ((x + 1f) * 0.5f * (PI * 0.5)).toFloat()
        return when (side) {
            CrossfaderSide.LEFT -> cos(theta).coerceIn(0f, 1f)
            CrossfaderSide.RIGHT -> sin(theta).coerceIn(0f, 1f)
            CrossfaderSide.THRU -> 1f
        }
    }

    /**
     * Computes final ExoPlayer output volume for a deck, including per-deck transition gain
     * and optional Talkover ducking.
     */
    fun effectiveVolume(
        deckVolume: Float,
        deckMuted: Boolean,
        crossfader: Float,
        side: CrossfaderSide,
        masterVolume: Float,
        masterMuted: Boolean,
        duckMultiplier: Float = 1f,
        transitionGain: Float = 1f
    ): Float {
        if (deckMuted || masterMuted) return 0f
        val cfGain = crossfaderGain(crossfader, side)
        return (deckVolume.coerceIn(0f, 1f) *
            cfGain *
            masterVolume.coerceIn(0f, 1f) *
            duckMultiplier.coerceIn(0.1f, 1f) *
            transitionGain.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }

    /**
     * Computes smooth per-deck transition gain along an equal-power S-curve for [fraction] in [0f..1f].
     */
    fun transitionDeckGain(startGain: Float, targetGain: Float, fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        val s = startGain.coerceIn(0f, 1f)
        val g = targetGain.coerceIn(0f, 1f)
        return (s + (g - s) * eased).coerceIn(0f, 1f)
    }

    /**
     * Smooth S-curve interpolated crossfader position between [fromPos] and [toPos]
     * for normalized progress [fraction] in [0f..1f].
     */
    fun smoothTransitionCrossfader(fromPos: Float, toPos: Float, fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        return (fromPos + (toPos - fromPos) * eased).coerceIn(-1f, 1f)
    }

    /**
     * Soft-clips summed 16-bit PCM deck + mic samples using tanh saturation to avoid harsh digital clipping.
     */
    fun softMixPcm16(deckSample: Short, micSample: Short, micGain: Float): Short {
        val d = deckSample / 32768.0
        val m = (micSample / 32768.0) * micGain.coerceIn(0f, 2.5f)
        val mixed = d + m
        val saturated = if (mixed in -0.92..0.92) mixed else tanh(mixed)
        return (saturated * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    /**
     * Normalized RMS amplitude meter value [0f..1f] for a 16-bit PCM buffer.
     */
    fun computeRmsLevel(samples: ShortArray, count: Int): Float {
        val n = count.coerceAtMost(samples.size)
        if (n <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until n) {
            val s = samples[i] / 32768.0
            sumSq += s * s
        }
        return (sqrt(sumSq / n) * 2.4).toFloat().coerceIn(0f, 1f)
    }
}
