package com.crow.mangax.ui.compose.card

import org.junit.Assert.assertEquals
import org.junit.Test

class ComicCoverProgressTest {
    @Test
    fun unknownOrCompletedProgressHasNoLabel() {
        assertEquals(0, coverProgressPercent(50, -1))
        assertEquals(0, coverProgressPercent(50, 0))
        assertEquals(0, coverProgressPercent(-1, 100))
        assertEquals(0, coverProgressPercent(100, 100))
        assertEquals(0, coverProgressPercent(101, 100))
    }

    @Test
    fun knownProgressUpdatesInFivePercentSteps() {
        assertEquals(0, coverProgressPercent(4, 100))
        assertEquals(5, coverProgressPercent(5, 100))
        assertEquals(45, coverProgressPercent(49, 100))
        assertEquals(95, coverProgressPercent(99, 100))
    }
}
