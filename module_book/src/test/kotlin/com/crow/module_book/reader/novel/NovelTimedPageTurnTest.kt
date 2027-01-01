package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NovelTimedPageTurnTest {
    @Test
    fun waitsForBindingAndAnimationBeforeTurningOrStopping() {
        for (hasNext in listOf(false, true)) {
            assertEquals(NovelTimedDecision.WAIT, novelTimedDecision(false, false, hasNext))
            assertEquals(NovelTimedDecision.WAIT, novelTimedDecision(true, true, hasNext))
        }
        assertEquals(NovelTimedDecision.TURN, novelTimedDecision(true, false, true))
        assertEquals(NovelTimedDecision.STOP, novelTimedDecision(true, false, false))
    }

    @Test
    fun numberInputAcceptsOnlyWholeValuesWithinBounds() {
        val range = 1..600
        assertEquals(1, novelNumberInRange("1", range))
        assertEquals(600, novelNumberInRange(" 600 ", range))
        for (text in listOf("", "0", "601", "-1", "1.5", "99999999999999999999")) {
            assertNull(novelNumberInRange(text, range))
        }
    }
}
