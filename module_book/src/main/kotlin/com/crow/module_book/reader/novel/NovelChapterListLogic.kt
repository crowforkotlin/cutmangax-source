package com.crow.module_book.reader.novel

/**
 * 章节目录的纯逻辑：只做内存中的筛选、排序与下标定位，不触发正文读取或分页。
 */
object NovelChapterListLogic {
    /**
     * 按原始顺序构建章节项；调用方按 chapters 记忆化，查询或排序变化时复用该列表。
     */
    fun buildEntries(chapters: List<String>): List<ChapterEntry> = chapters.mapIndexed { index, title -> ChapterEntry(index, title) }

    /**
     * 按标题（忽略大小写、去首尾空白）或原始章号筛选，再按正序/倒序返回。
     * 空查询返回全部章节，结果项始终携带原始下标与原始章号。
     */
    fun filterAndSort(
        entries: List<ChapterEntry>,
        query: String,
        descending: Boolean,
    ): List<ChapterEntry> {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isEmpty()) {
            return if (descending) entries.asReversed() else entries
        }
        // 数字查询只解析一次，限定规范十进制写法以保持与原字符串比较一致的匹配行为
        val numericQuery = normalizedQuery.toIntOrNull()?.takeIf { it.toString() == normalizedQuery }
        val filtered =
            entries.filter { entry ->
                matches(entry, normalizedQuery, numericQuery)
            }
        return if (descending) filtered.asReversed() else filtered
    }

    /** 在当前显示列表中查找原始章下标，找不到时返回 -1。 */
    fun positionOf(
        entries: List<ChapterEntry>,
        originalIndex: Int,
    ): Int = entries.indexOfFirst { it.originalIndex == originalIndex }

    private fun matches(
        entry: ChapterEntry,
        normalizedQuery: String,
        numericQuery: Int?,
    ): Boolean {
        if (entry.title.contains(normalizedQuery, ignoreCase = true)) return true
        return numericQuery != null && entry.displayNumber == numericQuery
    }
}
