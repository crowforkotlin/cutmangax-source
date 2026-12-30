package com.crow.module_book.ui.helper

import kotlinx.serialization.Serializable
import java.util.Calendar

public data class ReadingPeriod(
    public val elapsedMs: Long,
    public val readingDays: Int,
    public val dailySections: Int,
)

public data class ReadingPeriods(
    public val week: ReadingPeriod,
    public val month: ReadingPeriod,
    public val year: ReadingPeriod,
)

/**
 * 周期阅读统计入口。
 *
 * 读取当天记录和按账号隔离的历史摘要，调用方需在 IO 线程执行。
 */
public object ReadingStatistics {
    public fun read(account: String): ReadingPeriods = ReadingJournal.readStatistics(account)
}

@Serializable
internal data class ReadingDaySummary(
    val day: Int,
    val elapsedMs: Long,
    val sections: Int,
)

/** 纯规则：日期编码沿用 Calendar 的年与年内日，避免额外时间库和系统版本限制。 */
internal object ReadingStatisticsRules {
    internal const val RETENTION_DAYS: Int = 370

    fun dayCode(calendar: Calendar): Int = calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR)

    fun isValidDay(day: Int): Boolean {
        if (day <= 0) return false
        val year = day / 1000
        val dayOfYear = day % 1000
        if (year <= 0 || dayOfYear <= 0) return false
        val maxDay = if (isLeapYear(year)) 366 else 365
        return dayOfYear <= maxDay
    }

    fun normalize(summary: ReadingDaySummary): ReadingDaySummary? {
        if (!isValidDay(summary.day) || summary.elapsedMs <= 0L || summary.sections < 0) return null
        return summary
    }

    fun archive(
        existing: List<ReadingDaySummary>,
        previous: ReadingDaySummary?,
        calendar: Calendar,
    ): List<ReadingDaySummary> {
        val today = dayCode(calendar)
        val cutoff = retentionCutoff(calendar)
        val merged = merge(existing)
        val old = previous?.let(::normalize)
        if (old != null && old.day in cutoff until today) {
            putNewest(merged, old)
        }
        // 归档只保留最近约 370 个自然日，且绝不写入今天或未来日期。
        return merged.values
            .filter { it.day in cutoff until today }
            .sortedBy { it.day }
    }

    fun periods(
        archive: List<ReadingDaySummary>,
        today: ReadingDaySummary?,
        calendar: Calendar,
    ): ReadingPeriods {
        val todayDay = dayCode(calendar)
        val merged = merge(archive)
        // 当天记录是唯一来源；先移除归档中的同一天，避免重复累计。
        merged.remove(todayDay)
        val current = today?.takeIf { it.day == todayDay }?.let(::normalize)
        if (current != null) merged[todayDay] = current
        return ReadingPeriods(
            week = period(merged, dayCode(startOfWeek(calendar)), todayDay),
            month = period(merged, dayCode(startOfMonth(calendar)), todayDay),
            year = period(merged, dayCode(startOfYear(calendar)), todayDay),
        )
    }

    private fun merge(entries: List<ReadingDaySummary>): MutableMap<Int, ReadingDaySummary> {
        val merged = LinkedHashMap<Int, ReadingDaySummary>()
        for (entry in entries) {
            val valid = normalize(entry) ?: continue
            putNewest(merged, valid)
        }
        return merged
    }

    // 同一天出现重复摘要时保留累计时长更大的那条，避免坏数据或回拨造成重复累计。
    private fun putNewest(
        merged: MutableMap<Int, ReadingDaySummary>,
        entry: ReadingDaySummary,
    ) {
        val current = merged[entry.day]
        if (isNewer(entry, current)) {
            merged[entry.day] = entry
        }
    }

    private fun isNewer(
        entry: ReadingDaySummary,
        current: ReadingDaySummary?,
    ): Boolean {
        if (current == null) return true
        if (entry.elapsedMs != current.elapsedMs) return entry.elapsedMs > current.elapsedMs
        return entry.sections > current.sections
    }

    private fun period(
        records: Map<Int, ReadingDaySummary>,
        start: Int,
        end: Int,
    ): ReadingPeriod {
        var elapsed = 0L
        var days = 0
        var sections = 0L
        for ((day, summary) in records) {
            if (day < start || day > end) continue
            elapsed = saturatedAdd(elapsed, summary.elapsedMs)
            days += 1
            sections += summary.sections
        }
        return ReadingPeriod(
            elapsedMs = elapsed,
            readingDays = days,
            dailySections = sections.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        )
    }

    private fun startOfWeek(calendar: Calendar): Calendar {
        val start = calendar.clone() as Calendar
        val offset = (start.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        start.add(Calendar.DAY_OF_MONTH, -offset)
        return start
    }

    private fun startOfMonth(calendar: Calendar): Calendar =
        (calendar.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }

    private fun startOfYear(calendar: Calendar): Calendar =
        (calendar.clone() as Calendar).apply {
            set(Calendar.DAY_OF_YEAR, 1)
        }

    private fun retentionCutoff(calendar: Calendar): Int {
        val cutoff = calendar.clone() as Calendar
        cutoff.add(Calendar.DAY_OF_YEAR, -(RETENTION_DAYS - 1))
        return dayCode(cutoff)
    }

    private fun isLeapYear(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

    private fun saturatedAdd(
        left: Long,
        right: Long,
    ): Long = if (left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right
}
