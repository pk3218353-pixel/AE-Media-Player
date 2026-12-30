package com.ae.mediaplayer.core.engine

import com.ae.mediaplayer.core.engine.audio.PianoSoundType
import com.ae.mediaplayer.core.engine.audio.RealPianoSynth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RealPianoSynthTest {

    @Test
    fun midiToFreq_matchesStandardConcertPitch() {
        assertEquals(440.0, RealPianoSynth.midiToFreq(69), 0.01) // A4
        assertEquals(261.63, RealPianoSynth.midiToFreq(60), 0.05) // C4
        assertEquals(523.25, RealPianoSynth.midiToFreq(72), 0.05) // C5
    }

    @Test
    fun allPianoSounds_renderCleanSustainedChordsWithoutClipping() {
        val synth = RealPianoSynth(sampleRate = 8_000)
        synth.sustainPedal = true
        PianoSoundType.entries.forEach { sound ->
            synth.soundType = sound
            // 5-note lush sustained chord
            listOf(48, 55, 60, 64, 67).forEachIndexed { idx, midi ->
                synth.noteOn(idx, midi)
            }
            val chunk = ShortArray(512)
            synth.renderChunk(chunk)
            val peak = chunk.maxOf { abs(it.toInt()) }
            assertTrue("${sound.name} should be audible (peak=$peak)", peak > 2_000)
            assertTrue("${sound.name} must stay cleanly below clipping ceiling (peak=$peak)", peak < 30_000)

            synth.globalPitchBendSemitones = 2.0
            synth.updatePitchBend(0, -1.0)
            synth.renderChunk(chunk)
            assertTrue("${sound.name} bend should stay clean", chunk.maxOf { abs(it.toInt()) } < 30_000)

            synth.globalPitchBendSemitones = 0.0
            synth.releaseAll()
            repeat(25) { synth.renderChunk(chunk) }
        }
    }
}
