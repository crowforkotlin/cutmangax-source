package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HistoryDateGroupingTest {
    @Test
    fun groupsByLocalNaturalDayAcrossMonthBoundary() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val jan31 = localMillis(2024, Calendar.JANUARY, 31, 23, 30, zone)
        val feb1 = localMillis(2024, Calendar.FEBRUARY, 1, 0, 30, zone)
        assertEquals(20240131, historyDayKey(jan31, zone))
        assertEquals(20240201, historyDayKey(feb1, zone))
        val stamp = historyDayStamp(feb1, zone)
        assertEquals(HistoryDayKind.TODAY, historyDayKind(historyDayKey(feb1, zone), stamp))
        assertEquals(HistoryDayKind.YESTERDAY, historyDayKind(historyDayKey(jan31, zone), stamp))
        val groups =
            groupLocalHistoryByDay(
                listOf(item("feb", feb1), item("jan", jan31)),
                zone,
            )
        assertEquals(listOf<Int?>(20240201, 20240131), groups.map { it.dayKey })
        assertEquals(listOf("feb", "jan"), groups.flatMap { group -> group.items.map { it.mUuid } })
    }

    @Test
    fun dayKeyDependsOnTimeZone() {
        val utc = TimeZone.getTimeZone("UTC")
        val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
        val instant = localMillis(2024, Calendar.JANUARY, 31, 20, 0, utc)
        assertEquals(20240131, historyDayKey(instant, utc))
        assertEquals(20240201, historyDayKey(instant, shanghai))
    }

    @Test
    fun yesterdayCrossesYearBoundary() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val now = localMillis(2025, Calendar.JANUARY, 1, 0, 10, zone)
        val stamp = historyDayStamp(now, zone)
        assertEquals(20250101, stamp.todayKey)
        assertEquals(20241231, stamp.yesterdayKey)
        val dec31 = localMillis(2024, Calendar.DECEMBER, 31, 23, 50, zone)
        val dec30 = localMillis(2024, Calendar.DECEMBER, 30, 23, 50, zone)
        assertEquals(HistoryDayKind.YESTERDAY, historyDayKind(historyDayKey(dec31, zone), stamp))
        assertEquals(HistoryDayKind.LOCAL_DATE, historyDayKind(historyDayKey(dec30, zone), stamp))
    }

    @Test
    fun yesterdayUsesCalendarDayAcrossDstSpringForward() {
        val zone = TimeZone.getTimeZone("America/Los_Angeles")
        val now = localMillis(2024, Calendar.MARCH, 11, 0, 30, zone)
        val stamp = historyDayStamp(now, zone)
        assertEquals(20240311, stamp.todayKey)
        assertEquals(20240310, stamp.yesterdayKey)
        val dstDay = localMillis(2024, Calendar.MARCH, 10, 23, 30, zone)
        assertEquals(20240310, historyDayKey(dstDay, zone))
        assertEquals(HistoryDayKind.YESTERDAY, historyDayKind(historyDayKey(dstDay, zone), stamp))
    }

    @Test
    fun unknownTimestampGetsUnknownHeader() {
        val zone = TimeZone.getTimeZone("UTC")
        val stamp = historyDayStamp(localMillis(2024, Calendar.JUNE, 1, 12, 0, zone), zone)
        assertNull(historyDayKey(0L, zone))
        assertNull(historyDayKey(-1L, zone))
        assertEquals(HistoryDayKind.UNKNOWN, historyDayKind(null, stamp))
        val groups =
            groupLocalHistoryByDay(
                listOf(item("unknown-a", 0L), item("unknown-b", -5L)),
                zone,
            )
        assertEquals(1, groups.size)
        assertNull(groups.single().dayKey)
        assertEquals(HistoryDayKind.UNKNOWN, historyDayKind(groups.single().dayKey, stamp))
        assertEquals(listOf("unknown-a", "unknown-b"), groups.single().items.map { it.mUuid })
    }

    @Test
    fun nonConsecutiveSameDayMergesIntoOneStableGroup() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val morning = localMillis(2024, Calendar.MARCH, 1, 8, 0, zone)
        val evening = localMillis(2024, Calendar.MARCH, 1, 20, 0, zone)
        val previousDay = localMillis(2024, Calendar.FEBRUARY, 29, 23, 50, zone)
        val groups =
            groupLocalHistoryByDay(
                listOf(
                    item("first", morning),
                    item("other-day", previousDay),
                    item("second", evening),
                ),
                zone,
            )
        assertEquals(listOf<Int?>(20240301, 20240229), groups.map { it.dayKey })
        assertEquals(listOf("first", "second"), groups[0].items.map { it.mUuid })
        assertEquals(morning, groups[0].labelTimestamp)
        assertEquals(listOf("other-day"), groups[1].items.map { it.mUuid })
    }

    @Test
    fun unknownTimestampsStayGroupedAcrossKnownDays() {
        val zone = TimeZone.getTimeZone("UTC")
        val day = localMillis(2024, Calendar.JUNE, 1, 12, 0, zone)
        val groups =
            groupLocalHistoryByDay(
                listOf(
                    item("unknown-a", 0L),
                    item("known", day),
                    item("unknown-b", -5L),
                ),
                zone,
            )
        assertEquals(listOf<Int?>(null, 20240601), groups.map { it.dayKey })
        assertEquals(listOf("unknown-a", "unknown-b"), groups[0].items.map { it.mUuid })
        assertEquals(listOf("known"), groups[1].items.map { it.mUuid })
        assertEquals(day, groups[1].labelTimestamp)
    }

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        zone: TimeZone,
    ): Long =
        Calendar
            .getInstance(zone)
            .apply {
                clear()
                set(year, month, day, hour, minute)
            }.timeInMillis

    private fun item(
        uuid: String,
        updatedAt: Long,
    ): LocalHistoryItem =
        LocalHistoryItem(
            mUuid = uuid,
            mName = uuid,
            mChapterName = "",
            mPage = -1,
            mUpdatedAt = updatedAt,
        )
}
