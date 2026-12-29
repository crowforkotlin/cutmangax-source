package com.crow.module_main.ui.compose.settings

/** 设置搜索的纯匹配逻辑，与 Compose 及资源解耦，便于 JVM 单测验证 */
internal object SettingsSearchMatcher {
    private val whitespaceRegex = Regex("\\s+")

    /** 按空白拆词并统一小写，空白查询返回空列表 */
    fun tokenize(query: String): List<String> =
        query
            .trim()
            .lowercase()
            .split(whitespaceRegex)
            .filter { it.isNotEmpty() }

    /** 复用已拆分的词，逐词忽略大小写匹配分类、标题或关键词 */
    fun matchesTokens(
        tokens: List<String>,
        category: String,
        title: String,
        keywords: List<String>,
    ): Boolean {
        if (tokens.isEmpty()) return true
        return tokens.all { token ->
            category.contains(token, ignoreCase = true) ||
                title.contains(token, ignoreCase = true) ||
                keywords.any { it.contains(token, ignoreCase = true) }
        }
    }
}
