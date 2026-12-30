package com.ae.mediaplayer.core.engine

import com.ae.mediaplayer.core.engine.audio.DubstepSynthLibrary
import com.ae.mediaplayer.core.engine.mixer.MixerMath
import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun smoothTransitionCrossfader_interpolatesEndpointsAndMidpoint() {
        assertEquals(-1f, MixerMath.smoothTransitionCrossfader(-1f, 1f, 0f), 0.001f)
        assertEquals(0f, MixerMath.smoothTransitionCrossfader(-1f, 1f, 0.5f), 0.001f)
        assertEquals(1f, MixerMath.smoothTransitionCrossfader(-1f, 1f, 1f), 0.001f)
    }

    @Test
    fun softMixPcm16_preventsHardOverflow() {
        val loud = MixerMath.softMixPcm16(Short.MAX_VALUE, Short.MAX_VALUE, 2.0f)
        assertTrue(loud in 1..Short.MAX_VALUE)
        val quiet = MixerMath.softMixPcm16(0, 0, 1.0f)
        assertEquals(0.toShort(), quiet)
    }

    @Test
    fun rmsLevel_isZeroForSilenceAndPositiveForTone() {
        assertEquals(0f, MixerMath.computeRmsLevel(ShortArray(64), 64), 0.001f)
        val tone = ShortArray(64) { 10_000 }
        assertTrue(MixerMath.computeRmsLevel(tone, 64) > 0.5f)
    }

    @Test
    fun wavHeader_hasValidRiffSignatureAndLength() {
        val header = DubstepSynthLibrary.buildWavHeader(1000, 44_100, channels = 1, bitsPerSample = 16)
        assertEquals(44, header.size)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))
    }

    @Test
    fun transitionDeckGain_rampsSmoothlyBetweenStartAndTarget() {
        assertEquals(0f, MixerMath.transitionDeckGain(0f, 1f, 0f), 0.001f)
        assertEquals(0.5f, MixerMath.transitionDeckGain(0f, 1f, 0.5f), 0.001f)
        assertEquals(1f, MixerMath.transitionDeckGain(0f, 1f, 1f), 0.001f)
        assertEquals(1f, MixerMath.transitionDeckGain(1f, 0f, 0f), 0.001f)
        assertEquals(0f, MixerMath.transitionDeckGain(1f, 0f, 1f), 0.001f)
    }
}
