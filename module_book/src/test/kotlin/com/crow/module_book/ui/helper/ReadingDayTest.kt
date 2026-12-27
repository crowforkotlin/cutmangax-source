package com.crow.module_book.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingDayTest {
    @Test fun countsDistinctSectionsAndResetsAtLocalMidnight() {
        val initial = ReadingDay(100).add(100, 1, 40_000).add(100, 1, 20_000).add(100, 2, 15_000)
        assertEquals(75_000L, initial.elapsed)
        assertEquals(2, initial.sections.size)
        assertEquals(ReadingDay(101, 1000, setOf(2)), initial.add(101, 2, 1000))
        assertEquals(initial, initial.add(100, 1, -100))
    }
}
