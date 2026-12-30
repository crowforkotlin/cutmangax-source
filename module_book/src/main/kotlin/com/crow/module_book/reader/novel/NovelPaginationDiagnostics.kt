package com.crow.module_book.reader.novel

import kotlin.math.roundToLong

/** 仅汇总数值，避免诊断数据持有正文、章节或版式标识。 */
internal class NovelPaginationDiagnostics {
    private var previousFrame = 0L
    private var windowStart = 0L
    private var frameCount = 0L
    private var frameTotal = 0L
    private var maxFrame = 0L
    private var overBudget = 0L
    private var estimatedMissed = 0L
    private var hits = 0L
    private var misses = 0L
    private var builds = 0L
    private var cancelled = 0L
    private var failed = 0L
    private var buildTotal = 0L
    private var maxBuild = 0L
    private var chapters = 0L
    private var reflows = 0L
    private var seenChapter = false
    private var seenLayout = false

    fun resetFrameBaseline() {
        previousFrame = 0
        windowStart = 0
    }

    fun windowLookup(hit: Boolean) {
        if (hit) hits++ else misses++
    }

    fun chapterChanged() {
        if (seenChapter) chapters++
        seenChapter = true
    }

    fun layoutChanged() {
        if (seenLayout) reflows++
        seenLayout = true
    }

    fun buildFinished(
        elapsedNanos: Long,
        outcome: BuildOutcome,
    ) {
        builds++
        when (outcome) {
            BuildOutcome.COMPLETE -> Unit
            BuildOutcome.CANCELLED -> cancelled++
            BuildOutcome.FAILED -> failed++
        }
        val elapsed = elapsedNanos.coerceAtLeast(0)
        buildTotal += elapsed
        maxBuild = maxOf(maxBuild, elapsed)
    }

    /** 帧时钟反映回调间隔，遗漏数量仅按当前刷新周期估算。 */
    fun frame(
        timeNanos: Long,
        refreshHz: Float,
    ): Boolean {
        if (windowStart == 0L) windowStart = timeNanos
        if (previousFrame != 0L && timeNanos > previousFrame) {
            val interval = timeNanos - previousFrame
            val hz = refreshHz.takeIf { it.isFinite() && it > 0f } ?: 60f
            val budget = 1_000_000_000.0 / hz
            frameCount++
            frameTotal += interval
            maxFrame = maxOf(maxFrame, interval)
            if (interval > budget * 1.5) {
                overBudget++
                estimatedMissed += (interval / budget).roundToLong().coerceAtLeast(1) - 1
            }
        }
        previousFrame = timeNanos
        return timeNanos - windowStart >= WINDOW_NANOS
    }

    fun takeSummary(): NovelPaginationSummary {
        val summary =
            NovelPaginationSummary(
                frames = frameCount,
                frameNanos = frameTotal,
                maxFrameNanos = maxFrame,
                overBudget = overBudget,
                estimatedMissed = estimatedMissed,
                hits = hits,
                misses = misses,
                builds = builds,
                cancelled = cancelled,
                failed = failed,
                buildNanos = buildTotal,
                maxBuildNanos = maxBuild,
                chapters = chapters,
                reflows = reflows,
            )
        frameCount = 0
        frameTotal = 0
        maxFrame = 0
        overBudget = 0
        estimatedMissed = 0
        hits = 0
        misses = 0
        builds = 0
        cancelled = 0
        failed = 0
        buildTotal = 0
        maxBuild = 0
        chapters = 0
        reflows = 0
        windowStart = previousFrame
        return summary
    }

    private companion object {
        const val WINDOW_NANOS = 5_000_000_000L
    }
}

internal enum class BuildOutcome { COMPLETE, CANCELLED, FAILED }

internal data class NovelPaginationSummary(
    val frames: Long,
    val frameNanos: Long,
    val maxFrameNanos: Long,
    val overBudget: Long,
    val estimatedMissed: Long,
    val hits: Long,
    val misses: Long,
    val builds: Long,
    val cancelled: Long,
    val failed: Long,
    val buildNanos: Long,
    val maxBuildNanos: Long,
    val chapters: Long,
    val reflows: Long,
)
