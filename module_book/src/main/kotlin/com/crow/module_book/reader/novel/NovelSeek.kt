package com.crow.module_book.reader.novel

import kotlin.math.roundToInt

/** 拖动条范围：章内按逐页页号或滚动段落，全卷按章节。 */
enum class NovelSeekScope {
    CHAPTER,
    VOLUME,
}

/** 松手后提交的统一目标；[originChapterIndex] 丢弃跨章迟到拖动，章内逐页带 [pageIndex]、滚动带 [itemIndex]，全卷带 [chapterIndex]。 */
data class NovelSeekTarget(
    val scope: NovelSeekScope,
    val originChapterIndex: Int,
    val chapterIndex: Int,
    val pageIndex: Int? = null,
    val itemIndex: Int? = null,
)

/** 拖动停靠点预览：统一表示页码、段落序号或章节序号及整章进度百分比。 */
internal data class NovelSeekPreview(
    val stop: Int,
    val stopCount: Int,
    val percent: Int,
)

/** 拖动条停靠点总数；空内容返回 0，滚动章内额外包含章首与章尾停靠点。 */
internal fun novelSeekStopCount(
    scope: NovelSeekScope,
    paged: Boolean,
    pageCount: Int,
    paragraphCount: Int,
    chapterCount: Int,
): Int =
    when (scope) {
        NovelSeekScope.CHAPTER ->
            if (paged) {
                pageCount.coerceAtLeast(0)
            } else if (paragraphCount > 0) {
                paragraphCount + 1
            } else {
                0
            }
        NovelSeekScope.VOLUME -> chapterCount.coerceAtLeast(0)
    }

/** 预览与提交共用的停靠点换算：连续值归一到最近整数停靠点，NaN 回落起点、越界夹到两端，首停靠点 0、末停靠点 100。 */
internal fun novelSeekPreview(
    scope: NovelSeekScope,
    raw: Float,
    paged: Boolean,
    pageCount: Int,
    paragraphCount: Int,
    chapterCount: Int,
): NovelSeekPreview? {
    val stopCount = novelSeekStopCount(scope, paged, pageCount, paragraphCount, chapterCount)
    if (stopCount <= 0) return null
    val maxStop = stopCount - 1
    val stop =
        when {
            maxStop <= 0 || raw.isNaN() || raw <= 0f -> 0
            raw >= maxStop.toFloat() -> maxStop
            else -> raw.roundToInt().coerceIn(0, maxStop)
        }
    val percent = if (stopCount == 1) 100 else ((stop.toLong() * 100L) / maxStop.toLong()).toInt()
    return NovelSeekPreview(stop, stopCount, percent)
}

/** 松手提交目标换算：与预览共用停靠点规则，单章、空内容与越界值都返回安全结果。 */
internal fun novelSeekTarget(
    scope: NovelSeekScope,
    raw: Float,
    originChapterIndex: Int,
    paged: Boolean,
    pageCount: Int,
    paragraphCount: Int,
    chapterCount: Int,
): NovelSeekTarget? {
    if (scope == NovelSeekScope.VOLUME && chapterCount <= 1) return null
    val preview = novelSeekPreview(scope, raw, paged, pageCount, paragraphCount, chapterCount) ?: return null
    val chapter = originChapterIndex
    return when (scope) {
        NovelSeekScope.VOLUME -> NovelSeekTarget(scope, chapter, preview.stop)
        NovelSeekScope.CHAPTER ->
            NovelSeekTarget(
                scope = scope,
                originChapterIndex = chapter,
                chapterIndex = chapter,
                pageIndex = preview.stop.takeIf { paged },
                itemIndex = preview.stop.takeIf { !paged },
            )
    }
}
