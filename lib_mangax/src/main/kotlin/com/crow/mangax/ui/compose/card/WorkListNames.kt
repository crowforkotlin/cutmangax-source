package com.crow.mangax.ui.compose.card

/** 网格不需要名称，列表按原顺序去除空白和重复项。 */
public inline fun <T> workListNames(
    grid: Boolean,
    values: List<T>,
    name: (T) -> String,
): String {
    if (grid) return ""
    val names = LinkedHashSet<String>()
    for (value in values) {
        val text = name(value).trim()
        if (text.isNotEmpty()) names.add(text)
    }
    return names.joinToString(", ")
}
