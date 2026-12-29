package com.crow.module_book.model.entity.comic.reader

/** 阅读休息提醒间隔策略：关闭或 15/30/45/60 分钟，其余值统一按关闭处理。 */
object ReadingBreakInterval {
    const val OFF = 0
    const val MINUTES_15 = 15
    const val MINUTES_30 = 30
    const val MINUTES_45 = 45
    const val MINUTES_60 = 60

    /** 设置页下拉选项顺序。 */
    val options: List<Int> = listOf(OFF, MINUTES_15, MINUTES_30, MINUTES_45, MINUTES_60)

    fun normalizeMinutes(value: Int): Int = if (value in options) value else OFF

    fun toMillis(minutes: Int): Long = normalizeMinutes(minutes) * 60_000L
}
