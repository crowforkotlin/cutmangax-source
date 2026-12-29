package com.crow.module_book.ui.helper

import com.crow.module_book.model.entity.comic.reader.ReadingBreakInterval

/**
 * 阅读休息提醒的纯逻辑状态机。
 *
 * 只累计有效阅读时长，不访问存储或时钟；暂停、覆盖或空闲时的片段只入账不提醒，
 * 恢复有效阅读后再补发一次提醒，并按间隔循环。
 */
internal class ReadingBreakReminder(
    private val intervalMinutes: () -> Int,
) {
    private var accumulatedMs: Long = 0L

    /**
     * 记录一段有效阅读片段。
     *
     * @param active 片段结束时是否仍处于前台、未覆盖且未空闲的有效阅读状态。
     * @return 本次是否应触发一次提醒。
     */
    fun onValidReading(
        durationMs: Long,
        active: Boolean,
    ): Boolean {
        if (durationMs <= 0L) return false
        val intervalMs = currentIntervalMs()
        if (intervalMs <= 0L) {
            accumulatedMs = 0L
            return false
        }
        accumulatedMs =
            if (durationMs > Long.MAX_VALUE - accumulatedMs) {
                Long.MAX_VALUE
            } else {
                accumulatedMs + durationMs
            }
        return consumeIfDue(active, intervalMs)
    }

    /** 恢复有效阅读但尚无新片段时，补发之前因暂停、覆盖或空闲延迟到期的提醒。 */
    fun onActiveReadingResumed(): Boolean {
        val intervalMs = currentIntervalMs()
        if (intervalMs <= 0L) {
            accumulatedMs = 0L
            return false
        }
        return consumeIfDue(active = true, intervalMs = intervalMs)
    }

    private fun currentIntervalMs(): Long = ReadingBreakInterval.toMillis(intervalMinutes())

    private fun consumeIfDue(
        active: Boolean,
        intervalMs: Long,
    ): Boolean {
        if (!active || accumulatedMs < intervalMs) return false
        accumulatedMs %= intervalMs
        return true
    }
}
