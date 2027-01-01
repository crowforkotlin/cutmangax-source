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

/** 保留占位位置，仅排序已加载项；未知值始终放在已知值之后。 */
internal fun <T : Any> sortSearchRows(
    rows: List<SearchRow<T>>,
    sort: SearchSort,
    popularity: (T) -> Int?,
    updated: (T) -> Long? = { null },
    ascending: Boolean = false,
): List<SearchRow<T>> {
    if (sort == SearchSort.Relevance && !ascending) return rows
    val loaded = rows.filter { it.item != null }
    val sorted =
        if (sort == SearchSort.Relevance) {
            loaded.asReversed()
        } else {
            fun value(row: SearchRow<T>): Long? =
                row.item?.let { if (sort == SearchSort.Updated) updated(it) else popularity(it)?.toLong() }
            loaded.sortedWith { first, second ->
                val a = value(first)
                val b = value(second)
                when {
                    a == null && b == null -> 0
                    a == null -> 1
                    b == null -> -1
                    ascending -> a.compareTo(b)
                    else -> b.compareTo(a)
                }
            }
        }.iterator()
    return rows.map { if (it.item == null) it else sorted.next() }
}

/** 本地排序可能把新页插到旧项之前，只有默认原序可安全自动预取。 */
internal fun usesExplicitSearchAppend(
    sort: SearchSort,
    ascending: Boolean,
): Boolean = sort != SearchSort.Relevance || ascending

internal data class SearchAppendRequest(
    val lastKey: String,
    val firstKey: Any?,
)

/** 使用原始分页边界识别新项，再定位到当前排序中的位置。 */
internal fun <T : Any> searchAppendTargetIndex(
    raw: List<SearchRow<T>>,
    sorted: List<SearchRow<T>>,
    previousLastKey: String,
): Int? {
    val boundary = raw.indexOfFirst { it.key == previousLastKey && it.item != null }
    if (boundary < 0) return null
    val newKeys =
        buildSet {
            for (index in boundary + 1 until raw.size) {
                if (raw[index].item != null) add(raw[index].key)
            }
        }
    if (newKeys.isEmpty()) return null
    return sorted.indexOfFirst { it.key in newKeys }.takeIf { it >= 0 }
}

/** 网格会按稳定键保留视口，追加后索引可能变化，定位时比较可见键。 */
internal fun isSearchAppendPosition(
    request: SearchAppendRequest,
    visibleKeys: Iterable<Any>,
    scrolling: Boolean,
): Boolean = !scrolling && request.firstKey != null && request.firstKey in visibleKeys
