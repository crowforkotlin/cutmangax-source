package com.crow.module_book.reader.novel

import kotlin.math.roundToInt

/**
 * 统一阅读位置：章序号、段序号、段内字符偏移。
 *
 * 字符偏移以**原始段落文本**为基准（不含排版时临时加的首行缩进），这样字号、行高、
 * 栏宽、双栏和横竖屏变化后，都能重新按当前版式定位到同一段同一行。
 */
data class NovelLocation(
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val charOffset: Int,
) : Comparable<NovelLocation> {
    /** 旧备份对应的正文可能已改版，越界时退回旧页码或列表位置。 */
    internal fun validIn(paragraphs: List<String>): NovelLocation? {
        val text = paragraphs.getOrNull(paragraphIndex) ?: return null
        return takeIf { charOffset in 0..text.length }
    }

    override fun compareTo(other: NovelLocation): Int {
        if (chapterIndex != other.chapterIndex) return chapterIndex.compareTo(other.chapterIndex)
        if (paragraphIndex != other.paragraphIndex) return paragraphIndex.compareTo(other.paragraphIndex)
        return charOffset.compareTo(other.charOffset)
    }
}

/**
 * 待恢复的章内位置。
 *
 * 新进度始终带统一位置 [location]；旧进度没有统一位置时，保留滚动模式的
 * 条目下标/像素偏移或逐页模式的页号作为兼容回退，保证旧数据仍能落回原处。
 */
data class NovelRestore(
    val chapterIndex: Int,
    val location: NovelLocation? = null,
    val atEnd: Boolean = false,
    val legacyScrollItemIndex: Int? = null,
    val legacyScrollOffset: Int = 0,
    val legacyPageIndex: Int? = null,
)

/** 正文区落位后交给 Activity 的统一落盘信息。 */
data class NovelSettledPosition(
    val location: NovelLocation,
    val pageIndex: Int = 0,
    val pageTotal: Int = 0,
    val legacyIndex: Int = -1,
    val legacyOffset: Int = 0,
)

/** 逐页模式当前已生效的页面绑定，用于区分用户翻页与外部换章/重排。 */
data class NovelPageBinding(
    val chapterIndex: Int,
    val layoutKey: String,
    val contentKey: String,
    val pageIndex: Int,
)

/** 滚动模式当前已生效的位置绑定，用于跨版式重排时保留阅读锚点。 */
data class NovelScrollBinding(
    val chapterIndex: Int,
    val layoutKey: String,
    val contentKey: String,
    val paragraphIndex: Int,
    val charOffset: Int,
)

/** 同一落位只上报一次，避免重组或窗口重定位重复触发换章/落盘。 */
class NovelSettleGate {
    private var lastKey: String? = null

    fun reset() {
        lastKey = null
    }

    fun shouldEmit(key: String): Boolean {
        if (key == lastKey) return false
        lastKey = key
        return true
    }
}

/** 逐页恢复页号解析：统一位置优先，其次旧页号/章末哨兵。 */
object NovelRestoreResolver {
    fun resolvePagedPage(
        pages: List<NovelPage>,
        restore: NovelRestore?,
        chapterIndex: Int,
        initialPage: Int,
    ): Int {
        if (pages.isEmpty()) return 0
        if (restore != null && restore.chapterIndex == chapterIndex) {
            if (restore.atEnd) return pages.lastIndex
            val location = restore.location
            if (location != null && location.chapterIndex == chapterIndex) {
                return NovelPaginationCore.pageIndexForLocation(
                    pages = pages,
                    paragraphIndex = location.paragraphIndex,
                    charOffset = location.charOffset,
                )
            }
            val legacyPage = restore.legacyPageIndex
            if (legacyPage != null) {
                return if (legacyPage < 0) pages.lastIndex else legacyPage.coerceIn(0, pages.lastIndex)
            }
        }
        if (initialPage < 0) return pages.lastIndex
        return initialPage.coerceIn(0, pages.lastIndex)
    }
}

/** 滚动模式目标：LazyColumn 条目下标、条目内像素偏移、以及对应的统一位置。 */
data class NovelScrollTarget(
    val itemIndex: Int,
    val offsetPx: Int,
    val location: NovelLocation,
)

/** 滚动模式恢复目标解析，纯计算以便对长段落/旧进度/重排做单元测试。 */
object NovelScrollResolver {
    fun resolveTarget(
        paragraphs: List<String>,
        restore: NovelRestore?,
        chapterIndex: Int,
        anchorLocation: NovelLocation?,
        sameChapterReflow: Boolean,
        metricsOf: (Int) -> NovelParagraphMetrics,
    ): NovelScrollTarget {
        if (paragraphs.isEmpty()) {
            return NovelScrollTarget(0, 0, NovelLocation(chapterIndex, 0, 0))
        }
        val lastIndex = paragraphs.lastIndex

        fun targetForLocation(
            location: NovelLocation,
            saved: NovelRestore? = null,
        ): NovelScrollTarget {
            val paragraphIndex = location.paragraphIndex.coerceIn(0, lastIndex)
            val raw = paragraphs[paragraphIndex]
            val charOffset = location.charOffset.coerceIn(0, raw.length)
            val normalized = NovelLocation(chapterIndex, paragraphIndex, charOffset)
            // 章首位置保留标题条目，和直接进入新章节时的界面一致
            val itemIndex = paragraphIndex + 1
            val sameItem = !sameChapterReflow && normalized == location && saved?.legacyScrollItemIndex == itemIndex
            if (!sameItem && paragraphIndex == 0 && charOffset == 0) {
                return NovelScrollTarget(0, 0, normalized)
            }
            val metrics = metricsOf(paragraphIndex)
            // 字符锚点只记录行首。旧像素仍在同一行时保留行内偏移，换行或越界后按字符重定位。
            val savedOffset =
                saved?.legacyScrollOffset?.takeIf { offset ->
                    sameItem && offset >= 0 && offset < metrics.height &&
                        NovelLocationMapper.charOffsetAtY(metrics, offset.toFloat(), raw.length) == charOffset
                }
            val offset = savedOffset ?: NovelLocationMapper.lineTopForChar(metrics, charOffset, raw.length).roundToInt().coerceAtLeast(0)
            return NovelScrollTarget(itemIndex, offset, normalized)
        }

        val pending = restore?.takeIf { it.chapterIndex == chapterIndex }
        if (pending != null) {
            if (pending.atEnd) {
                return NovelScrollTarget(
                    itemIndex = lastIndex + 1,
                    offsetPx = 0,
                    location = NovelLocation(chapterIndex, lastIndex, 0),
                )
            }
            val location = pending.location
            if (location != null && location.chapterIndex == chapterIndex) {
                return targetForLocation(location, pending)
            }
            val legacyIndex = pending.legacyScrollItemIndex
            if (legacyIndex != null) {
                if (legacyIndex <= 0) {
                    return NovelScrollTarget(0, 0, NovelLocation(chapterIndex, 0, 0))
                }
                val paragraphIndex = (legacyIndex - 1).coerceIn(0, lastIndex)
                val raw = paragraphs[paragraphIndex]
                val offset = pending.legacyScrollOffset.coerceAtLeast(0)
                val charOffset =
                    NovelLocationMapper.charOffsetAtY(
                        metrics = metricsOf(paragraphIndex),
                        yPx = offset.toFloat(),
                        rawLength = raw.length,
                    )
                return NovelScrollTarget(
                    itemIndex = legacyIndex.coerceIn(0, paragraphs.size),
                    offsetPx = offset,
                    location = NovelLocation(chapterIndex, paragraphIndex, charOffset),
                )
            }
            // 旧逐页页号缺少旧版式时无法精确映射到滚动位置，退到章首
            return targetForLocation(NovelLocation(chapterIndex, 0, 0))
        }

        if (sameChapterReflow && anchorLocation != null && anchorLocation.chapterIndex == chapterIndex) {
            return targetForLocation(anchorLocation)
        }
        return targetForLocation(NovelLocation(chapterIndex, 0, 0))
    }
}
