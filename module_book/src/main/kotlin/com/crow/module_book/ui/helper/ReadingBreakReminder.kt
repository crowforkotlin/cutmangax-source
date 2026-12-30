package com.crow.module_book.ui.helper

import com.crow.module_book.model.entity.comic.reader.ReadingBreakInterval

/** 仅累计有效阅读时长，设置变化后重新开始当前间隔。 */
internal class ReadingBreakReminder(
    private val revision: () -> Long = { 0L },
    private val intervalMinutes: () -> Int,
) {
    private var lastRevision = 0L
    private var intervalMs = 0L
    private var accumulatedMs = 0L
    private var targetMs = 0L
    var isShowing = false
        private set

    fun syncInterval() {
        val current = ReadingBreakInterval.toMillis(intervalMinutes())
        val currentRevision = revision()
        if (current == intervalMs && currentRevision == lastRevision) return
        lastRevision = currentRevision
        intervalMs = current
        accumulatedMs = 0L
        targetMs = current
        isShowing = false
    }

    fun onValidReading(
        durationMs: Long,
        active: Boolean,
    ): Boolean {
        syncInterval()
        if (durationMs > 0L && intervalMs > 0L && !isShowing) {
            accumulatedMs += minOf(durationMs, Long.MAX_VALUE - accumulatedMs)
        }
        return showIfDue(active)
    }

    private fun showIfDue(active: Boolean): Boolean {
        if (!active || intervalMs <= 0L || isShowing || accumulatedMs < targetMs) return false
        isShowing = true
        return true
    }

    fun snooze() {
        syncInterval()
        if (!isShowing) return
        accumulatedMs = 0L
        targetMs = 5 * 60_000L
        isShowing = false
    }

    fun dismiss() {
        syncInterval()
        if (!isShowing) return
        accumulatedMs = 0L
        targetMs = intervalMs
        isShowing = false
    }
}
