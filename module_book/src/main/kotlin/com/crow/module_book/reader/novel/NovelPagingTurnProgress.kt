package com.crow.module_book.reader.novel

import kotlin.math.abs

/** 翻页请求使用同一份稳定窗口与绑定位置，避免连续输入从动画中间页重新起算。 */
internal data class NovelTurnContext(
    val window: NovelPagingWindow,
    val settled: NovelPageKey,
    val hasPrevChapter: Boolean,
    val hasNextChapter: Boolean,
    val hasPrevVolume: Boolean = false,
    val hasNextVolume: Boolean = false,
)

internal data class NovelTurnUpdate(
    val progress: NovelTurnProgress,
    val chapterDelta: Int = 0,
)

/** 待到达目标、窗口外净方向和等待绑定的净方向统一由此持有。 */
internal data class NovelTurnProgress(
    val target: NovelPageKey? = null,
    val overflow: Int = 0,
    val queued: Int = 0,
) {
    fun queue(direction: Int): NovelTurnProgress = if (direction == 1 || direction == -1) copy(queued = queued + direction) else this

    fun request(
        context: NovelTurnContext,
        direction: Int,
    ): NovelTurnUpdate {
        val decision = decide(context, target, overflow, direction)
        return NovelTurnUpdate(copy(target = decision.target, overflow = decision.overflow), decision.chapterDelta)
    }

    fun drain(context: NovelTurnContext): NovelTurnUpdate {
        if (queued == 0) return NovelTurnUpdate(this)
        var nextTarget = target
        var nextOverflow = overflow
        var chapterDelta = 0
        val direction = if (queued > 0) 1 else -1
        repeat(abs(queued)) {
            val decision = decide(context, nextTarget, nextOverflow, direction)
            nextTarget = decision.target
            nextOverflow = decision.overflow
            if (decision.chapterDelta != 0) chapterDelta = decision.chapterDelta
        }
        return NovelTurnUpdate(NovelTurnProgress(nextTarget, nextOverflow), chapterDelta)
    }

    fun resume(context: NovelTurnContext): NovelTurnUpdate {
        val decision =
            NovelPagingTurnPlanner.resume(
                window = context.window,
                settled = context.settled,
                currentOverflow = overflow,
                hasPrevChapter = context.hasPrevChapter,
                hasNextChapter = context.hasNextChapter,
            )
        return NovelTurnUpdate(copy(target = decision.target, overflow = decision.overflow), decision.chapterDelta)
    }

    fun arrived(key: NovelPageKey?): NovelTurnProgress = if (target == key) copy(target = null) else this

    fun interrupted(
        key: NovelPageKey,
        keepTarget: Boolean,
    ): NovelTurnProgress = if (target == key && !keepTarget) copy(target = null) else this

    private fun decide(
        context: NovelTurnContext,
        target: NovelPageKey?,
        overflow: Int,
        direction: Int,
    ): NovelTurnDecision =
        NovelPagingTurnPlanner.request(
            window = context.window,
            settled = context.settled,
            currentTarget = target,
            currentOverflow = overflow,
            direction = direction,
            hasPrevChapter = context.hasPrevChapter,
            hasNextChapter = context.hasNextChapter,
            hasAdjacentVolume = if (direction > 0) context.hasNextVolume else context.hasPrevVolume,
        )
}
