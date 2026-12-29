package com.crow.module_main.ui.compose.history

import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 本地自然日分组键：yyyyMMdd；时间未知（非正时间戳）返回 null。
 *
 * 用 Calendar 按指定时区取年月日，不用固定 24 小时减法，跨月、跨年与夏令时都由日历字段处理，兼容 API 23。
 */
internal fun historyDayKey(
    timestampMs: Long,
    timeZone: TimeZone,
): Int? {
    if (timestampMs <= 0L) return null
    return Calendar.getInstance(timeZone).dayKeyFor(timestampMs)
}

/** 今天 / 昨天在本地自然日下的分组键，供标题判断使用。 */
internal data class HistoryDayStamp(
    val todayKey: Int,
    val yesterdayKey: Int,
    val timeZoneId: String,
)

/** 由当前时刻和时区算出今天、昨天的自然日键；日期或时区变化后重算即可刷新标题。 */
internal fun historyDayStamp(
    nowMs: Long,
    timeZone: TimeZone,
): HistoryDayStamp {
    val calendar =
        Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
        }
    val todayKey = calendar.localDayKey()
    calendar.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayKey = calendar.localDayKey()
    return HistoryDayStamp(
        todayKey = todayKey,
        yesterdayKey = yesterdayKey,
        timeZoneId = timeZone.id,
    )
}

/** 标题类型：今天、昨天、本地年月日或时间未知。 */
internal enum class HistoryDayKind { TODAY, YESTERDAY, LOCAL_DATE, UNKNOWN }

internal fun historyDayKind(
    dayKey: Int?,
    stamp: HistoryDayStamp,
): HistoryDayKind =
    when (dayKey) {
        null -> HistoryDayKind.UNKNOWN
        stamp.todayKey -> HistoryDayKind.TODAY
        stamp.yesterdayKey -> HistoryDayKind.YESTERDAY
        else -> HistoryDayKind.LOCAL_DATE
    }

/** 一个本地自然日分组；items 保持原始倒序，不重排。 */
internal data class LocalHistoryGroup(
    val dayKey: Int?,
    val labelTimestamp: Long,
    val items: List<LocalHistoryItem>,
)

/** 按本地自然日稳定分组，保持原条目顺序；同一自然日只生成一个标题。 */
internal fun groupLocalHistoryByDay(
    items: List<LocalHistoryItem>,
    timeZone: TimeZone,
): List<LocalHistoryGroup> {
    if (items.isEmpty()) return emptyList()
    // 整批复用同一个 Calendar，避免逐条创建实例；保留稳定 map 以合并非连续同日条目。
    val calendar = Calendar.getInstance(timeZone)
    val grouped = LinkedHashMap<Int?, MutableList<LocalHistoryItem>>()
    for (item in items) {
        val key = calendar.dayKeyFor(item.mUpdatedAt)
        grouped.getOrPut(key) { ArrayList() }.add(item)
    }
    val groups =
        grouped.map { (key, dayItems) ->
            LocalHistoryGroup(
                dayKey = key,
                labelTimestamp = dayItems.first().mUpdatedAt,
                items = dayItems,
            )
        }
    return groups
}

/** 复用同一个 DateFormat，避免为每个条目或每个标题重复创建格式器。 */
internal class HistoryDateLabeler(
    timeZone: TimeZone,
    locale: Locale,
) {
    private val formatter: DateFormat =
        DateFormat.getDateInstance(DateFormat.LONG, locale).apply {
            this.timeZone = timeZone
        }

    fun format(timestampMs: Long): String = formatter.format(Date(timestampMs))
}

private fun Calendar.localDayKey(): Int =
    get(Calendar.YEAR) * 10000 +
        (get(Calendar.MONTH) + 1) * 100 +
        get(Calendar.DAY_OF_MONTH)

private fun Calendar.dayKeyFor(timestampMs: Long): Int? {
    if (timestampMs <= 0L) return null
    timeInMillis = timestampMs
    return localDayKey()
}
