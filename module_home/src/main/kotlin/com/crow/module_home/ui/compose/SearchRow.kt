package com.crow.module_home.ui.compose

internal data class SearchRow<T : Any>(
    val key: String,
    val item: T?,
)

internal fun <T : Any> searchRows(
    snapshot: List<T?>,
    pathWord: (T) -> String,
): List<SearchRow<T>> {
    val counts = mutableMapOf<String, Int>()
    return snapshot.mapIndexed { index, item ->
        val key =
            if (item == null) {
                "placeholder:$index"
            } else {
                val id = pathWord(item)
                val occurrence = counts[id] ?: 0
                counts[id] = occurrence + 1
                "result:$occurrence:$id"
            }
        SearchRow(key, item)
    }
}

/** 保留占位位置，在已加载条目之间稳定排序，避免访问远处索引触发连续分页。 */
internal fun <T : Any> sortSearchRows(
    rows: List<SearchRow<T>>,
    sort: SearchSort,
    popularity: (T) -> Int?,
    updated: (T) -> Long? = { null },
): List<SearchRow<T>> {
    if (sort == SearchSort.Relevance) return rows
    val sorted =
        rows
            .filter { it.item != null }
            .sortedByDescending { row ->
                row.item?.let { if (sort == SearchSort.Updated) updated(it) else popularity(it)?.toLong() }
            }.iterator()
    return rows.map { if (it.item == null) it else sorted.next() }
}
