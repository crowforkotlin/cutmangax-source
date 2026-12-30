package com.crow.module_book.reader.canvas

/** 避免列表前插或裁剪后对同一阅读位置重复回写进度。 */
internal class ComicCanvasProgressTracker {
    private var chapterId = 0
    private var pagePos = 0
    private var offset = 0
    private var percent: Int? = null
    private var initialized = false

    fun update(
        chapterId: Int,
        pagePos: Int,
        offset: Int,
        percent: Int?,
    ): Boolean {
        if (initialized && this.chapterId == chapterId && this.pagePos == pagePos &&
            this.offset == offset && this.percent == percent
        ) {
            return false
        }
        initialized = true
        this.chapterId = chapterId
        this.pagePos = pagePos
        this.offset = offset
        this.percent = percent
        return true
    }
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
