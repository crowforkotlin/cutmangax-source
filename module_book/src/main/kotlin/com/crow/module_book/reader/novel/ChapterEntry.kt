package com.crow.module_book.reader.novel

/**
 * 章节列表项：保留原始下标，排序与筛选后仍以原始下标作为点击回调和列表 key。
 */
data class ChapterEntry(
    val originalIndex: Int,
    val title: String,
) {
    val displayNumber: Int
        get() = originalIndex + 1
}
