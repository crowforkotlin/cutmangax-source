package com.crow.module_main.ui.view

import kotlin.math.ceil

internal class UpdateTransferSampler(
    private val throttleMs: Long = DEFAULT_THROTTLE_MS,
    private val smoothing: Double = DEFAULT_SMOOTHING,
) {
    init {
        require(throttleMs >= 0L)
        require(smoothing > 0.0 && smoothing <= 1.0)
    }

    var speedBytesPerSecond: Double = 0.0
        private set

    var remainingSeconds: Long = UNKNOWN_REMAINING
        private set

    var hasSpeed: Boolean = false
        private set

    private var initialized = false
    private var windowStartBytes = 0L
    private var windowStartAtMs = 0L
    private var lastObservedBytes = 0L
    private var lastObservedAtMs = 0L
    private var lastTotal = 0L
    private var completed = false

    fun sample(
        bytes: Long,
        total: Long,
        nowMs: Long,
    ): Boolean {
        val safeBytes = if (bytes > 0L) bytes else 0L
        val safeTotal = if (total > 0L) total else 0L

        if (!initialized) {
            reset(safeBytes, safeTotal, nowMs)
            return true
        }

        // 总长变化、进度低于最近观测或时钟回退都重置窗口，窗内回退也不能混入整窗速度。
        if (safeTotal != lastTotal || safeBytes < lastObservedBytes || nowMs < lastObservedAtMs) {
            reset(safeBytes, safeTotal, nowMs)
            return true
        }

        lastObservedBytes = safeBytes
        lastObservedAtMs = nowMs
        val isComplete = safeTotal > 0L && safeBytes >= safeTotal
        val elapsed = nowMs - windowStartAtMs
        if (isComplete) {
            remainingSeconds = 0L
            if (completed) return false
            // 结束不足一窗时不估算速度，避免把尾段突发误算成虚高速度。
            if (elapsed > 0L && elapsed >= throttleMs) {
                finishWindow(safeBytes, safeTotal, nowMs)
            }
            completed = true
            return true
        }

        // 窗口内只做回退检测、完成判断和最近观测更新，满窗后才计算速度与平滑剩余时间。
        if (elapsed > 0L && elapsed >= throttleMs) {
            finishWindow(safeBytes, safeTotal, nowMs)
            return true
        }
        return false
    }

    private fun finishWindow(
        bytes: Long,
        total: Long,
        nowMs: Long,
    ) {
        val elapsed = nowMs - windowStartAtMs
        val delta = bytes - windowStartBytes
        if (delta > 0L) {
            val instant = delta * 1000.0 / elapsed
            speedBytesPerSecond =
                if (hasSpeed) {
                    speedBytesPerSecond + (instant - speedBytesPerSecond) * smoothing
                } else {
                    instant
                }
            hasSpeed = true
        } else if (hasSpeed) {
            // 整窗无新增字节时按平滑衰减，避免停滞仍显示旧速度。
            speedBytesPerSecond *= 1.0 - smoothing
            if (speedBytesPerSecond <= 0.0) {
                speedBytesPerSecond = 0.0
                hasSpeed = false
            }
        }
        windowStartBytes = bytes
        windowStartAtMs = nowMs
        updateRemaining(bytes, total)
    }

    private fun reset(
        bytes: Long,
        total: Long,
        nowMs: Long,
    ) {
        initialized = true
        windowStartBytes = bytes
        windowStartAtMs = nowMs
        lastObservedBytes = bytes
        lastObservedAtMs = nowMs
        lastTotal = total
        speedBytesPerSecond = 0.0
        hasSpeed = false
        completed = total > 0L && bytes >= total
        remainingSeconds = if (completed) 0L else UNKNOWN_REMAINING
    }

    private fun updateRemaining(
        bytes: Long,
        total: Long,
    ) {
        if (!hasSpeed || speedBytesPerSecond <= 0.0 || total <= 0L) {
            remainingSeconds = UNKNOWN_REMAINING
            return
        }
        val remaining = total - bytes
        if (remaining <= 0L) {
            remainingSeconds = 0L
            return
        }
        val estimate = ceil(remaining / speedBytesPerSecond).toLong()
        remainingSeconds = if (estimate > 0L) estimate else 1L
    }

    companion object {
        const val DEFAULT_THROTTLE_MS = 1_000L
        const val DEFAULT_SMOOTHING = 0.3
        const val UNKNOWN_REMAINING = -1L
    }
}
