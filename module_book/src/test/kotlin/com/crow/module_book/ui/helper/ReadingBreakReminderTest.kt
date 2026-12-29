package com.crow.module_book.ui.helper

import com.crow.module_book.model.entity.comic.reader.ReadingBreakInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingBreakReminderTest {
    @Test
    fun disabledIntervalNeverReminds() {
        val reminder = ReadingBreakReminder { ReadingBreakInterval.OFF }
        repeat(10) {
            assertFalse(reminder.onValidReading(FIFTEEN_MINUTES, active = true))
        }
        assertFalse(reminder.onActiveReadingResumed())
    }

    @Test
    fun crossChapterReadingAccumulatesWithinSession() {
        val reminder = ReadingBreakReminder { 15 }
        assertFalse(reminder.onValidReading(9 * MINUTE, active = true))
        assertFalse(reminder.onValidReading(5 * MINUTE, active = true))
        assertTrue(reminder.onValidReading(1 * MINUTE, active = true))
    }

    @Test
    fun pausedAndCoveredReadingOnlyAccumulatesUntilActiveAgain() {
        val paused = ReadingBreakReminder { 15 }
        assertFalse(paused.onValidReading(10 * MINUTE, active = true))
        assertFalse(paused.onValidReading(5 * MINUTE, active = false))
        assertTrue(paused.onActiveReadingResumed())
        assertFalse(paused.onValidReading(14 * MINUTE, active = true))
        assertTrue(paused.onValidReading(1 * MINUTE, active = true))

        val covered = ReadingBreakReminder { 15 }
        assertFalse(covered.onValidReading(FIFTEEN_MINUTES, active = false))
        assertTrue(covered.onValidReading(30_000L, active = true))
    }

    @Test
    fun reminderRepeatsEveryInterval() {
        val reminder = ReadingBreakReminder { 15 }
        var reminders = 0
        repeat(90) {
            if (reminder.onValidReading(30_000L, active = true)) reminders++
        }
        assertEquals(3, reminders)
    }

    @Test
    fun invalidIntervalAndDurationAreHandledSafely() {
        listOf(-15, 1, 14, 16, 29, 31, 44, 46, 59, 61, 120, Int.MIN_VALUE, Int.MAX_VALUE).forEach { invalid ->
            val reminder = ReadingBreakReminder { invalid }
            assertFalse(reminder.onValidReading(FIFTEEN_MINUTES, active = true))
            assertFalse(reminder.onActiveReadingResumed())
        }
        assertEquals(0, ReadingBreakInterval.normalizeMinutes(10))
        assertEquals(0L, ReadingBreakInterval.toMillis(-15))

        val duration = ReadingBreakReminder { 15 }
        assertFalse(duration.onValidReading(0L, active = true))
        assertFalse(duration.onValidReading(-1L, active = true))
        assertFalse(duration.onValidReading(FIFTEEN_MINUTES - 1L, active = true))
        assertTrue(duration.onValidReading(1L, active = true))

        val huge = ReadingBreakReminder { 15 }
        assertTrue(huge.onValidReading(Long.MAX_VALUE, active = true))
        assertTrue(huge.onValidReading(Long.MAX_VALUE, active = true))
    }

    private companion object {
        const val MINUTE = 60_000L
        const val FIFTEEN_MINUTES = 15 * MINUTE
    }
}
