package com.ae.mediaplayer.core.engine

import com.ae.mediaplayer.core.engine.audio.DubstepEngineType
import com.ae.mediaplayer.core.engine.audio.DubstepPatch
import com.ae.mediaplayer.core.engine.audio.DubstepSynthEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DubstepSynthEngineTest {

    @Test
    fun allEightEngines_produceNonSilentBoundedPcm() {
        DubstepEngineType.entries.forEach { engine ->
            val patch = DubstepPatch(engine = engine, bpm = 140, bars = 1)
            val pcm = DubstepSynthEngine.synthesizePcm(patch, sampleRate = 8_000)
            assertTrue("${engine.name} should not be empty", pcm.isNotEmpty())
            val maxAmp = pcm.maxOf { abs(it.toInt()) }
            assertTrue("${engine.name} should be audible (max=$maxAmp)", maxAmp > 2_000)
            assertTrue("${engine.name} must not clip past Short.MAX_VALUE", maxAmp <= Short.MAX_VALUE)
        }
    }

    @Test
    fun duration_scalesWithBarsAndBpm() {
        val oneBar = DubstepPatch(bpm = 120, bars = 1)
        val twoBars = DubstepPatch(bpm = 120, bars = 2)
        assertEquals(2000L, oneBar.durationMs)
        assertEquals(4000L, twoBars.durationMs)
    }

    @Test
    fun waveformPeaks_returnsRequestedNormalizedBuckets() {
        val pcm = ShortArray(400) { if (it % 2 == 0) 16_384 else -16_384 }
        val peaks = DubstepSynthEngine.computeWaveformPeaks(pcm, buckets = 32)
        assertEquals(32, peaks.size)
        assertTrue(peaks.all { it in 0f..1f })
        assertTrue(peaks[0] in 0.48f..0.52f)
    }
}
