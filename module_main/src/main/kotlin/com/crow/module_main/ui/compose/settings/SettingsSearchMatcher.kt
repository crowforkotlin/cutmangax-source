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

    /**
     * 具体控件行的匹配规则：
     * 1. 所有词都要命中页面、分组、标题或别名，允许“页面词 + 子项词”组合；
     * 2. 至少一个词命中子项自身标题或别名，避免只搜页面/分组名时展开整页子项。
     */
    fun matchesItem(
        tokens: List<String>,
        pageTitle: String,
        sectionTitle: String?,
        title: String,
        aliases: List<String>,
    ): Boolean {
        if (tokens.isEmpty()) return false
        val category =
            if (sectionTitle.isNullOrBlank()) {
                pageTitle
            } else {
                "$pageTitle $sectionTitle"
            }
        if (!matchesTokens(tokens, category, title, aliases)) return false
        return tokens.any { token ->
            matchesTokens(listOf(token), category = "", title = title, keywords = aliases)
        }
    }
}

/** 已按当前语言解析好的可搜索控件行，纯数据便于单测跨页匹配 */
internal data class SettingsSearchEntry(
    val key: String,
    val tab: SettingsTab,
    val pageTitle: String,
    val sectionTitle: String?,
    val title: String,
    val aliases: List<String>,
    /** 当前语言下的结果副标题，预解析后避免每次查询重复拼装 */
    val description: String = "",
)

/** 空白查询返回空列表，非空查询按词匹配并保持资源表声明顺序 */
internal fun matchSettingsEntries(
    entries: List<SettingsSearchEntry>,
    query: String,
): List<SettingsSearchEntry> = filterSettingsEntries(entries, SettingsSearchMatcher.tokenize(query))

/** 复用已拆分的词单次遍历过滤条目，避免查询过程中反复构造中间集合 */
internal fun filterSettingsEntries(
    entries: List<SettingsSearchEntry>,
    tokens: List<String>,
): List<SettingsSearchEntry> {
    if (tokens.isEmpty()) return emptyList()
    return entries.filter { entry ->
        SettingsSearchMatcher.matchesItem(
            tokens = tokens,
            pageTitle = entry.pageTitle,
            sectionTitle = entry.sectionTitle,
            title = entry.title,
            aliases = entry.aliases,
        )
    }
}
