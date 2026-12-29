package com.crow.module_book.ui.compose

/** 下载管理作品列表的排序方式；默认保持缓存快照原有顺序。 */
enum class DownloadSortOrder {
    DEFAULT,
    NAME_ASC,
    SIZE_DESC,
}

/**
 * 只在内存快照上按关键词过滤，不触发扫描或网络。
 *
 * 标题与 pathword 都先 trim 再忽略大小写匹配，关键词同样 trim；
 * 空关键词直接返回原列表，保持对象引用不变以减少无谓重组。
 */
internal fun filterDownloadRows(
    rows: List<DownloadRow>,
    query: String,
): List<DownloadRow> {
    val keyword = query.trim()
    if (keyword.isEmpty()) return rows
    return rows.filter { row ->
        row.title.trim().contains(keyword, ignoreCase = true) ||
            row.pathword.trim().contains(keyword, ignoreCase = true)
    }
}

/**
 * 对已过滤列表排序；排序稳定，同值保持进入排序前的先后次序。
 *
 * 名称按 trim 后忽略大小写升序；占用直接用 Long.compareTo 比较，避免相减溢出。
 */
internal fun sortDownloadRows(
    rows: List<DownloadRow>,
    order: DownloadSortOrder,
): List<DownloadRow> =
    when (order) {
        DownloadSortOrder.DEFAULT -> rows
        DownloadSortOrder.NAME_ASC ->
            rows.sortedWith(
                Comparator<DownloadRow> { left, right ->
                    left.title.trim().compareTo(right.title.trim(), ignoreCase = true)
                },
            )
        DownloadSortOrder.SIZE_DESC ->
            rows.sortedWith(
                Comparator<DownloadRow> { left, right ->
                    right.totalBytes.compareTo(left.totalBytes)
                },
            )
    }

/** 先过滤后排序，避免对已被关键词排除的条目做多余比较。 */
internal fun filterAndSortDownloadRows(
    rows: List<DownloadRow>,
    query: String,
    order: DownloadSortOrder,
): List<DownloadRow> {
    val filtered = filterDownloadRows(rows, query)
    if (filtered.isEmpty()) return filtered
    return sortDownloadRows(filtered, order)
}
