package com.crow.module_book.reader.novel

/** 跨章和程序定位期间等待绑定，稳定到章末且没有下一页时停止。 */
internal enum class NovelTimedDecision {
    WAIT,
    STOP,
    TURN,
}

internal const val NOVEL_TIMED_SETTLE_TIMEOUT_MS = 15_000L

internal fun novelTimedDecision(
    bindingMatches: Boolean,
    busy: Boolean,
    hasNext: Boolean,
): NovelTimedDecision =
    when {
        !bindingMatches || busy -> NovelTimedDecision.WAIT
        !hasNext -> NovelTimedDecision.STOP
        else -> NovelTimedDecision.TURN
    }
