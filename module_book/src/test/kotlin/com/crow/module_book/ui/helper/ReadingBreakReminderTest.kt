package com.crow.module_book.ui.helper

import com.crow.module_book.model.entity.comic.reader.ReadingBreakInterval
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingBreakReminderTest {
    @Test
    fun disabledAndInvalidIntervalsNeverRemind() {
        listOf(ReadingBreakInterval.OFF, -15, 1, 14, 16, Int.MAX_VALUE).forEach { interval ->
            val reminder = ReadingBreakReminder { interval }
            assertFalse(reminder.onValidReading(Long.MAX_VALUE, active = true))
            assertFalse(reminder.onValidReading(0L, active = true))
        }
    }

    @Test
    fun snoozeUsesValidReadingAndCanRepeat() {
        val reminder = ReadingBreakReminder { 15 }
        assertFalse(reminder.onValidReading(15 * MINUTE - 1, active = true))
        assertTrue(reminder.onValidReading(1, active = true))
        assertFalse(reminder.onValidReading(MINUTE, active = true))
        reminder.snooze()
        assertFalse(reminder.onValidReading(5 * MINUTE - 1, active = true))
        assertTrue(reminder.onValidReading(1, active = true))
        reminder.snooze()
        assertFalse(reminder.onValidReading(5 * MINUTE, active = false))
        assertTrue(reminder.onValidReading(0L, active = true))
        assertFalse(reminder.onValidReading(0L, active = true))
    }

    @Test
    fun dismissRestoresOriginalInterval() {
        val reminder = ReadingBreakReminder { 30 }
        assertTrue(reminder.onValidReading(30 * MINUTE, active = true))
        reminder.snooze()
        assertTrue(reminder.onValidReading(5 * MINUTE, active = true))
        reminder.dismiss()
        assertFalse(reminder.onValidReading(5 * MINUTE, active = true))
        assertTrue(reminder.onValidReading(25 * MINUTE, active = true))
    }

    @Test
    fun changingOrDisablingIntervalInvalidatesSnoozeAndVisibleReminder() {
        var interval = 15
        val reminder = ReadingBreakReminder { interval }
        assertTrue(reminder.onValidReading(15 * MINUTE, active = true))
        reminder.snooze()
        assertFalse(reminder.onValidReading(4 * MINUTE, active = true))
        interval = 30
        reminder.syncInterval()
        assertFalse(reminder.onValidReading(29 * MINUTE, active = true))
        assertTrue(reminder.onValidReading(MINUTE, active = true))
        interval = ReadingBreakInterval.OFF
        reminder.syncInterval()
        assertFalse(reminder.isShowing)
        interval = 15
        assertFalse(reminder.onValidReading(14 * MINUTE, active = true))
        assertTrue(reminder.onValidReading(MINUTE, active = true))
    }

    @Test
    fun switchingAwayAndBackInvalidatesEvenWhenIntervalMatches() {
        var revision = 0L
        val reminder = ReadingBreakReminder(revision = { revision }) { 15 }
        assertTrue(reminder.onValidReading(15 * MINUTE, active = true))
        reminder.snooze()
        assertFalse(reminder.onValidReading(4 * MINUTE, active = true))
        revision += 2
        reminder.syncInterval()
        assertFalse(reminder.onValidReading(MINUTE, active = true))
        assertTrue(reminder.onValidReading(14 * MINUTE, active = true))
    }

    @Test
    fun repeatedActionsDoNotResetAnActiveSnooze() {
        val reminder = ReadingBreakReminder { 15 }
        assertTrue(reminder.onValidReading(15 * MINUTE, active = true))
        reminder.snooze()
        assertFalse(reminder.onValidReading(4 * MINUTE, active = true))
        reminder.snooze()
        reminder.dismiss()
        assertTrue(reminder.onValidReading(MINUTE, active = true))
    }

    @Test
    fun pausedOrCoveredReadingDefersPresentationUntilActive() {
        val reminder = ReadingBreakReminder { 15 }
        assertFalse(reminder.onValidReading(10 * MINUTE, active = true))
        assertFalse(reminder.onValidReading(5 * MINUTE, active = false))
        assertFalse(reminder.onValidReading(0L, active = false))
        assertTrue(reminder.onValidReading(0L, active = true))
    }

    @Test
    fun supportedLongIntervalsAndInvalidBoundaries() {
        for (minutes in listOf(45, 60)) {
            val reminder = ReadingBreakReminder { minutes }
            assertFalse(reminder.onValidReading(minutes * MINUTE - 1, active = true))
            assertTrue(reminder.onValidReading(1L, active = true))
        }
        for (minutes in listOf(0, Int.MIN_VALUE, 46, 61, Int.MAX_VALUE)) {
            val reminder = ReadingBreakReminder { minutes }
            assertFalse(reminder.onValidReading(Long.MAX_VALUE, active = true))
        }
    }

    @Test
    fun chapterChangesAccumulateValidReading() {
        val clock = ReadingClock(timeoutMs = 120 * MINUTE)
        val reminder = ReadingBreakReminder { 45 }
        clock.onResume(0L)
        clock.show("第一章", 0L)
        val first = clock.show("第二章", 20 * MINUTE)!!
        assertFalse(reminder.onValidReading(first.duration, active = true))
        val second = clock.show("第三章", 40 * MINUTE)!!
        assertFalse(reminder.onValidReading(second.duration, active = true))
        val third = clock.flush(45 * MINUTE)!!
        assertTrue(reminder.onValidReading(third.duration, active = true))
    }

    @Test
    fun invalidDurationsAndOverflowAreSafe() {
        val reminder = ReadingBreakReminder { 15 }
        assertFalse(reminder.onValidReading(0, active = true))
        assertFalse(reminder.onValidReading(-1, active = true))
        assertFalse(reminder.onValidReading(Long.MAX_VALUE - 1, active = false))
        assertTrue(reminder.onValidReading(Long.MAX_VALUE, active = true))
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
