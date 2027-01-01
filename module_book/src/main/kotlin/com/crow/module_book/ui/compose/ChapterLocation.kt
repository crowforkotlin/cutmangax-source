package com.crow.module_book.ui.compose

import com.crow.module_book.model.resp.comic_info.Group

internal fun chapterGroupKey(entry: Map.Entry<String, Group>): String = entry.key.ifBlank { entry.value.mPathWord }.ifBlank { "default" }

internal data class ChapterLocation(
    val group: String,
    val groupIndex: Int,
    val page: Int,
)

internal fun chapterPageCount(total: Int): Int = if (total <= 0) 1 else (total - 1) / 100 + 1

internal fun needsFirstChapterPage(
    page: Int,
    total: Int,
    empty: Boolean,
): Boolean = page > 0 && (page >= chapterPageCount(total) || empty)

/** 分组顺序可能变化，按路径恢复；目录缩短时回到该组的第一段。 */
internal fun restoreChapterLocation(
    groups: List<Pair<String, Int>>,
    savedGroup: String?,
    savedPage: Int,
): ChapterLocation {
    // 直接按原列表定位并校验数量，避免复制分组列表及 Pair，同时保留同键空组回退语义。
    val target = savedGroup?.ifBlank { "default" }
    val savedPosition =
        if (target == null) -1 else groups.indexOfFirst { it.first.ifBlank { "default" } == target }
    val savedIndex = savedPosition.takeIf { it >= 0 && groups[it].second > 0 } ?: -1
    val index =
        if (savedIndex >= 0) savedIndex else groups.indexOfFirst { it.second > 0 }.coerceAtLeast(0)
    val group = groups.getOrNull(index) ?: return ChapterLocation("default", 0, 0)
    val pages = chapterPageCount(group.second)
    val page = savedPage.takeIf { savedIndex >= 0 && it in 0 until pages } ?: 0
    return ChapterLocation(group.first.ifBlank { "default" }, index, page)
}
