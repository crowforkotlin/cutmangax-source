package com.crow.module_book.reader.canvas

import androidx.compose.foundation.lazy.LazyListItemInfo
import com.crow.module_book.reader.chrome.pagedReadPercent
import com.crow.module_book.reader.chrome.stripReadPercent
import kotlin.math.abs

internal data class ComicCanvasProgress(
    val chapterId: Int,
    val pagePos: Int,
    val offset: Int,
    val percent: Int,
)

/** 避免列表前插或裁剪后对同一阅读位置重复回写进度。 */
internal class ComicCanvasProgressTracker {
    private var last: ComicCanvasProgress? = null

    fun update(progress: ComicCanvasProgress): Boolean {
        if (last == progress) return false
        last = progress
        return true
    }
}

/** 拖动中的中心页只用于预取，过渡卡不代表已经读到下一章。 */
internal data class ComicPagerSample(
    val index: Int,
    val restored: Boolean,
    val settled: Boolean,
) {
    fun progress(
        item: ComicCanvasItem,
        totalPages: Int,
    ): ComicCanvasProgress? {
        if (!restored || !settled) return null
        val lastPage =
            when (item) {
                is ComicCanvasItem.SinglePage -> item.pagePos
                is ComicCanvasItem.DoubleSpread -> (item.pages.lastOrNull()?.mChapterPagePos ?: return null) + 1
                else -> return null
            }
        return ComicCanvasProgress(item.chapterId, item.pagePos, 0, pagedReadPercent(item.pagePos, lastPage, totalPages))
    }
}

/** 长图的几何中心可能离视口很远，按实际覆盖中线的条目翻页和预取。 */
internal fun stripCenterIndex(
    visible: List<LazyListItemInfo>,
    viewportStart: Int,
    viewportEnd: Int,
): Int? {
    val center = (viewportStart + viewportEnd) / 2
    return visible.firstOrNull { it.offset <= center && it.offset.toLong() + it.size > center }?.index
        ?: visible.minByOrNull { abs(it.offset.toLong() + it.size / 2 - center) }?.index
}

/** 续读从首张可见正文图恢复，百分比按同章最后一张进入视口的正文图计算。 */
internal fun stripCanvasProgress(
    items: List<ComicCanvasItem>,
    visible: List<LazyListItemInfo>,
    viewportStart: Int,
    viewportEnd: Int,
    chapterTotals: Map<Int, Int>,
): ComicCanvasProgress? {
    if (viewportStart >= viewportEnd) return null

    fun visiblePage(info: LazyListItemInfo): ComicCanvasItem.SinglePage? {
        if (info.size <= 0 || info.offset >= viewportEnd || info.offset.toLong() + info.size <= viewportStart) return null
        return items.getOrNull(info.index) as? ComicCanvasItem.SinglePage
    }

    val first = visible.firstOrNull { visiblePage(it) != null } ?: return null
    val page = items[first.index] as ComicCanvasItem.SinglePage
    val last = visible.lastOrNull { visiblePage(it)?.chapterId == page.chapterId } ?: first
    val percent =
        stripReadPercent(
            pagePos = items[last.index].pagePos,
            pageOffset = last.offset,
            pageSize = last.size,
            viewportEndOffset = viewportEnd,
            totalPages = chapterTotals[page.chapterId] ?: 0,
        )
    return ComicCanvasProgress(page.chapterId, page.pagePos, (first.offset - viewportStart).coerceAtMost(0), percent)
}

/** 布局索引可能暂时属于旧列表，键一致后才允许回写进度。 */
internal fun comicLayoutKeyMatches(
    items: List<ComicCanvasItem>,
    index: Int,
    layoutKey: Any,
): Boolean = items.getOrNull(index)?.key == layoutKey

/** 只在列表替换时查找旧视口键，避免长章节超出布局的近邻键索引范围。 */
internal fun resolveComicAnchorIndex(
    items: List<ComicCanvasItem>,
    key: String?,
    currentIndex: Int,
): Int? {
    if (key == null) return null
    if (items.getOrNull(currentIndex)?.key == key) return currentIndex
    return items.indexOfFirst { it.key == key }.takeIf { it >= 0 }
}

/** 保存最近一次有效布局的位置，列表切换期间不使用尚未校验的索引。 */
internal class ComicViewportAnchor {
    var key: String? = null
        private set
    var offset: Int = 0
        private set
    var fraction: Float = 0f
        private set

    fun record(
        key: String,
        offset: Int = 0,
        fraction: Float = 0f,
    ) {
        this.key = key
        this.offset = offset
        this.fraction = fraction
    }
}

/** Compose 的 effect 按相等性比较键，列表替换需要按引用识别。 */
internal class ComicItemsIdentity(
    private val items: List<ComicCanvasItem>,
) {
    override fun equals(other: Any?): Boolean = other is ComicItemsIdentity && items === other.items

    override fun hashCode(): Int = System.identityHashCode(items)
}
