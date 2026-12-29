package com.ae.mediaplayer.core.engine

import com.ae.mediaplayer.core.engine.mixer.MixerMath
import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import org.junit.Assert.assertEquals
import org.junit.Test

class MixerMathTest {

    @Test
    fun crossfader_fullLeftFavorsLeftAndMutesRight() {
        assertEquals(1f, MixerMath.crossfaderGain(-1f, CrossfaderSide.LEFT), 0.001f)
        assertEquals(0f, MixerMath.crossfaderGain(-1f, CrossfaderSide.RIGHT), 0.001f)
        assertEquals(1f, MixerMath.crossfaderGain(-1f, CrossfaderSide.THRU), 0.001f)
    }

    @Test
    fun crossfader_fullRightFavorsRightAndMutesLeft() {
        assertEquals(0f, MixerMath.crossfaderGain(1f, CrossfaderSide.LEFT), 0.001f)
        assertEquals(1f, MixerMath.crossfaderGain(1f, CrossfaderSide.RIGHT), 0.001f)
    }

    @Test
    fun crossfader_centerMaintainsEqualPower() {
        val left = MixerMath.crossfaderGain(0f, CrossfaderSide.LEFT)
        val right = MixerMath.crossfaderGain(0f, CrossfaderSide.RIGHT)
        assertEquals(0.7071f, left, 0.002f)
        assertEquals(0.7071f, right, 0.002f)
        assertEquals(1.0f, left * left + right * right, 0.002f)
    }

    @Test
    fun effectiveVolume_respectsMuteAndMasterGain() {
        assertEquals(0f, MixerMath.effectiveVolume(1f, true, 0f, CrossfaderSide.THRU, 1f, false), 0.001f)
        assertEquals(0f, MixerMath.effectiveVolume(1f, false, 0f, CrossfaderSide.THRU, 1f, true), 0.001f)
        assertEquals(0.4f, MixerMath.effectiveVolume(0.8f, false, 0f, CrossfaderSide.THRU, 0.5f, false), 0.001f)
    }
}
