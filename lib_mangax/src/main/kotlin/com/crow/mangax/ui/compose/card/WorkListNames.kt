package com.crow.mangax.ui.compose.card

/** 按原顺序清理名称，空白与重复项不占卡片空间。 */
public inline fun <T> workNames(
    values: List<T>,
    name: (T) -> String,
): String {
    val names = LinkedHashSet<String>()
    for (value in values) {
        val text = name(value).trim()
        if (text.isNotEmpty()) names.add(text)
    }
    return names.joinToString(", ")
}

/** 分类等仅列表显示的字段在网格模式下无需整理。 */
public inline fun <T> workListNames(
    grid: Boolean,
    values: List<T>,
    name: (T) -> String,
): String = if (grid) "" else workNames(values, name)
