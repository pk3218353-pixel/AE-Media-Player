package com.ae.mediaplayer.core.engine

import com.ae.mediaplayer.core.engine.audio.AudioExtractorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioExtractorUtilsTest {

    @Test
    fun clampTrimRange_enforcesValidBounds() {
        assertEquals(0L to 10_000L, AudioExtractorUtils.clampTrimRange(-500L, 99_999L, 10_000L))
        assertEquals(5_000L to 5_500L, AudioExtractorUtils.clampTrimRange(5_000L, 5_100L, 10_000L))
        assertEquals(2_000L to 8_000L, AudioExtractorUtils.clampTrimRange(2_000L, 8_000L, 10_000L))
    }

    @Test
    fun buildOutputFileName_sanitizesSpecialChars() {
        val name = AudioExtractorUtils.buildOutputFileName("My Cool Video (HD)!", "m4a", "20261230_120000")
        assertEquals("My_Cool_Video_HD_20261230_120000.m4a", name)
    }

    @Test
    fun isDirectlyMuxableInMp4_detectsAacOnly() {
        assertTrue(AudioExtractorUtils.isDirectlyMuxableInMp4("audio/mp4a-latm"))
        assertFalse(AudioExtractorUtils.isDirectlyMuxableInMp4("audio/opus"))
        assertFalse(AudioExtractorUtils.isDirectlyMuxableInMp4("audio/flac"))
    }
}
