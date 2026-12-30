package com.crow.module_book.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class ReadingStatisticsRulesTest {
    private val rules = ReadingStatisticsRules

    @Test
    fun weekStartsMondayAndCrossesYearBoundary() {
        val today = calendar(2025, 1, 1)
        val archive =
            listOf(
                summary(2024, 12, 29, 100, 1),
                summary(2024, 12, 30, 200, 2),
                summary(2024, 12, 31, 300, 3),
            )
        val result = rules.periods(archive, summary(2025, 1, 1, 400, 4), today)

        assertEquals(ReadingPeriod(900, 3, 9), result.week)
        assertEquals(ReadingPeriod(400, 1, 4), result.month)
        assertEquals(ReadingPeriod(400, 1, 4), result.year)
    }

    @Test
    fun monthAndYearHandleLeapDay() {
        val today = calendar(2024, 3, 1)
        val archive =
            listOf(
                summary(2024, 2, 25, 100, 1),
                summary(2024, 2, 29, 200, 2),
            )
        val result = rules.periods(archive, summary(2024, 3, 1, 300, 3), today)

        assertEquals(ReadingPeriod(500, 2, 5), result.week)
        assertEquals(ReadingPeriod(300, 1, 3), result.month)
        assertEquals(ReadingPeriod(600, 3, 6), result.year)
        assertTrue(rules.isValidDay(rules.dayCode(calendar(2024, 2, 29))))
        assertTrue(rules.isValidDay(2024366))
        assertFalse(rules.isValidDay(2024367))
        assertFalse(rules.isValidDay(2023366))
        assertTrue(rules.isValidDay(2023365))
    }

    @Test
    fun todayOverridesArchiveAndDuplicatesCountOnce() {
        val today = calendar(2025, 1, 10)
        val archive =
            listOf(
                summary(2025, 1, 10, 999, 9),
                summary(2025, 1, 10, 1000, 10),
                summary(2025, 1, 9, 300, 3),
                summary(2025, 1, 9, 200, 1),
                summary(2025, 1, 8, 0, 4),
                summary(2025, 1, 7, -5, 1),
                summary(2025, 1, 6, 100, -1),
                ReadingDaySummary(2025367, 100, 1),
                ReadingDaySummary(2025000, 100, 1),
            )
        val result = rules.periods(archive, summary(2025, 1, 10, 500, 2), today)

        val expected = ReadingPeriod(800, 2, 5)
        assertEquals(expected, result.week)
        assertEquals(expected, result.month)
        assertEquals(expected, result.year)
    }

    @Test
    fun archiveKeepsRecentWindowAndDropsTodayAndFuture() {
        val today = calendar(2025, 1, 10)
        val cutoff = dayCalendar(today, -(rules.RETENTION_DAYS - 1))
        val tooOld = summaryOn(dayCalendar(cutoff, -1), 200, 2)
        val oldestKept = summaryOn(cutoff, 100, 1)
        val yesterday = summary(2025, 1, 9, 300, 3)
        val duplicateYesterday = summary(2025, 1, 9, 200, 1)
        val archive =
            listOf(
                oldestKept,
                tooOld,
                duplicateYesterday,
                summary(2025, 1, 10, 400, 4),
                summary(2025, 1, 11, 500, 5),
            )

        val result = rules.archive(archive, yesterday, today)

        assertEquals(listOf(oldestKept, yesterday), result)
        assertTrue(result.all { it.day in rules.dayCode(cutoff) until rules.dayCode(today) })
        assertNull(rules.normalize(ReadingDaySummary(0, 10, 1)))
        assertNull(rules.normalize(ReadingDaySummary(2025001, 0, 1)))
        assertNull(rules.normalize(ReadingDaySummary(2025001, 10, -1)))
        assertEquals(ReadingDaySummary(2025001, 10, 0), rules.normalize(ReadingDaySummary(2025001, 10, 0)))
    }

    @Test
    fun archiveSizeStaysBoundedToRetentionWindow() {
        val today = calendar(2025, 1, 10)
        val entries =
            (1 until 400).map { offset ->
                summaryOn(dayCalendar(today, -offset), offset.toLong(), 1)
            }

        val result = rules.archive(entries, null, today)

        assertEquals(rules.RETENTION_DAYS - 1, result.size)
        assertEquals(rules.dayCode(dayCalendar(today, -(rules.RETENTION_DAYS - 1))), result.first().day)
        assertEquals(rules.dayCode(dayCalendar(today, -1)), result.last().day)
    }

    @Test
    fun clockRollbackIgnoresFutureEntries() {
        val today = calendar(2025, 1, 10)
        val future = summary(2025, 1, 11, 500, 5)
        val yesterday = summary(2025, 1, 9, 300, 3)
        val archive = listOf(future, yesterday)

        val rolledBack = rules.archive(archive, future, today)
        val result = rules.periods(archive, future, today)

        assertEquals(listOf(yesterday), rolledBack)
        assertEquals(ReadingPeriod(300, 1, 3), result.week)
        assertEquals(ReadingPeriod(300, 1, 3), result.month)
        assertEquals(ReadingPeriod(300, 1, 3), result.year)
    }

    @Test
    fun badDataDoesNotOverflowTotals() {
        val today = calendar(2025, 1, 10)
        val archive =
            listOf(
                ReadingDaySummary(rules.dayCode(calendar(2025, 1, 9)), Long.MAX_VALUE - 10, Int.MAX_VALUE),
                ReadingDaySummary(rules.dayCode(calendar(2025, 1, 8)), 20, 5),
            )
        val result = rules.periods(archive, null, today)

        assertEquals(Long.MAX_VALUE, result.week.elapsedMs)
        assertEquals(2, result.week.readingDays)
        assertEquals(Int.MAX_VALUE, result.week.dailySections)
    }

    private fun calendar(
        year: Int,
        month: Int,
        day: Int,
    ): Calendar =
        GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }

    private fun dayCalendar(
        base: Calendar,
        offset: Int,
    ): Calendar =
        (base.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, offset)
        }

    private fun summary(
        year: Int,
        month: Int,
        day: Int,
        elapsedMs: Long,
        sections: Int,
    ): ReadingDaySummary = summaryOn(calendar(year, month, day), elapsedMs, sections)

    private fun summaryOn(
        calendar: Calendar,
        elapsedMs: Long,
        sections: Int,
    ): ReadingDaySummary =
        ReadingDaySummary(
            day = rules.dayCode(calendar),
            elapsedMs = elapsedMs,
            sections = sections,
        )
}
