package com.crow.module_book.reader.novel

/**
 * 分页结果的有界 LRU 缓存。
 *
 * 只在主线程访问；后台预分页只负责计算不可变的 [NovelPage] 列表，回到主线程后才写入这里，
 * 因此不存在跨线程共享 Compose 测量器或缓存的问题。
 */
class NovelPageCache(
    private val maxEntries: Int = 8,
) {
    private data class CacheKey(
        val chapterIndex: Int,
        val contentKey: String,
        val layoutKey: String,
    )

    private class Entry(
        val pages: List<NovelPage>,
        var groupedColumns: Int = 1,
        var halfStep: Boolean = false,
        var grouped: List<NovelPage> = pages,
    )

    private val entries = LinkedHashMap<CacheKey, Entry>(16, 0.75f, true)

    fun get(
        chapterIndex: Int,
        contentKey: String,
        layoutKey: String,
    ): List<NovelPage>? = entries[CacheKey(chapterIndex, contentKey, layoutKey)]?.pages

    /** 每个几何缓存只保留最近使用的分栏结果，随原条目一起逐出。 */
    fun grouped(
        chapterIndex: Int,
        contentKey: String,
        layoutKey: String,
        columns: Int,
        halfStep: Boolean,
    ): List<NovelPage> {
        val entry = entries[CacheKey(chapterIndex, contentKey, layoutKey)] ?: return emptyList()
        if (entry.groupedColumns != columns || entry.halfStep != halfStep) {
            entry.grouped = NovelPaginationCore.groupPages(entry.pages, columns, halfStep)
            entry.groupedColumns = columns
            entry.halfStep = halfStep
        }
        return entry.grouped
    }

    fun put(
        chapterIndex: Int,
        contentKey: String,
        layoutKey: String,
        pages: List<NovelPage>,
    ): List<NovelPage> {
        entries[CacheKey(chapterIndex, contentKey, layoutKey)] = Entry(pages)
        val limit = maxEntries.coerceAtLeast(1)
        while (entries.size > limit) {
            val iterator = entries.keys.iterator()
            if (!iterator.hasNext()) break
            iterator.next()
            iterator.remove()
        }
        return pages
    }

    fun getOrPut(
        chapterIndex: Int,
        contentKey: String,
        layoutKey: String,
        producer: () -> List<NovelPage>,
    ): List<NovelPage> {
        get(chapterIndex, contentKey, layoutKey)?.let { return it }
        return put(chapterIndex, contentKey, layoutKey, producer())
    }

    /** 版式变化后丢弃旧版式结果，避免切回旧字号时误用过期分页。 */
    fun retainLayout(layoutKey: String) {
        val iterator = entries.keys.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().layoutKey != layoutKey) iterator.remove()
        }
    }

    /** 正文内容变化后丢弃同章旧内容结果。 */
    fun invalidateChapter(
        chapterIndex: Int,
        keepContentKey: String? = null,
    ) {
        val iterator = entries.keys.iterator()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (key.chapterIndex == chapterIndex && key.contentKey != keepContentKey) {
                iterator.remove()
            }
        }
    }

    fun size(): Int = entries.size

    fun clear() {
        entries.clear()
    }
}
