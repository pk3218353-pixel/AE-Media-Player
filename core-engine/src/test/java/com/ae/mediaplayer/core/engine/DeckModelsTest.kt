package com.ae.mediaplayer.core.engine

import com.ae.mediaplayer.core.engine.model.AbLoopState
import com.ae.mediaplayer.core.engine.model.DeckId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckModelsTest {

    @Test
    fun deckId_hasFourSlotsForFutureDjMixer() {
        assertEquals(4, DeckId.entries.size)
        assertEquals(0, DeckId.DECK_1.index)
        assertEquals(3, DeckId.DECK_4.index)
    }

    @Test
    fun abLoop_isActiveOnlyWhenEndExceedsStartAndEnabled() {
        assertFalse(AbLoopState(startMs = 5000L, endMs = null, isEnabled = true).isActive)
        assertFalse(AbLoopState(startMs = 5000L, endMs = 4000L, isEnabled = true).isActive)
        assertFalse(AbLoopState(startMs = 1000L, endMs = 9000L, isEnabled = false).isActive)
        assertTrue(AbLoopState(startMs = 1000L, endMs = 9000L, isEnabled = true).isActive)
    }
}
