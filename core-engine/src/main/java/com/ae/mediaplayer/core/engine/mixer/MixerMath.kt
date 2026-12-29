package com.ae.mediaplayer.core.engine.mixer

import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure equal-power crossfader math for smooth DJ deck transitions without center volume dip.
 */
object MixerMath {
    /**
     * Returns the crossfader gain multiplier [0f..1f] for a deck assigned to [side]
     * when the crossfader is at [crossfader] in [-1f (Left) .. 0f (Center) .. +1f (Right)].
     */
    fun crossfaderGain(crossfader: Float, side: CrossfaderSide): Float {
        if (side == CrossfaderSide.THRU) return 1f
        val x = crossfader.coerceIn(-1f, 1f)
        // Map [-1, +1] -> [0, PI/2]
        val theta = ((x + 1f) * 0.5f * (PI * 0.5)).toFloat()
        return when (side) {
            CrossfaderSide.LEFT -> cos(theta).coerceIn(0f, 1f)
            CrossfaderSide.RIGHT -> sin(theta).coerceIn(0f, 1f)
            CrossfaderSide.THRU -> 1f
        }
    }

    /**
     * Computes final ExoPlayer output volume for a deck.
     */
    fun effectiveVolume(
        deckVolume: Float,
        deckMuted: Boolean,
        crossfader: Float,
        side: CrossfaderSide,
        masterVolume: Float,
        masterMuted: Boolean
    ): Float {
        if (deckMuted || masterMuted) return 0f
        val cfGain = crossfaderGain(crossfader, side)
        return (deckVolume.coerceIn(0f, 1f) * cfGain * masterVolume.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }
}
