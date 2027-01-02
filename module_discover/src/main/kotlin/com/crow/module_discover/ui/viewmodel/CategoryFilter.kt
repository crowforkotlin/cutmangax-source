package com.crow.module_discover.ui.viewmodel

import java.net.URLEncoder

/** 分类和作者使用独立参数，结构化分页键保留各项边界。 */
data class CategoryFilter(
    val novel: Boolean,
    val theme: String,
    val ordering: String,
    val region: String = "",
    val author: String = "",
)

/** 导航参数只编码一次，空作者标识不能进入全站列表。 */
fun authorCategoryRoute(
    destination: String,
    name: String,
    author: String,
): String? {
    if (name.isBlank() || author.isBlank()) return null

    fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    return "$destination?theme=&title=${encode(name)}&author=${encode(author)}"
}
