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
