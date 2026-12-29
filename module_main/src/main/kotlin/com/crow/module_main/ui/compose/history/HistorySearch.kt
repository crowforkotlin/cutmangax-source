package com.crow.module_main.ui.compose.history

/**
 * 搜索词归一化：去掉首尾空白；空串表示不过滤，界面和过滤共用同一份结果。
 */
internal fun historySearchQuery(raw: String): String = raw.trim()

/**
 * 关键词已归一化后按书名与章节两个字段匹配，忽略大小写；空关键词视为全部匹配。
 * 使用固定参数而不是 vararg 或 List，避免每个条目每次按键都分配临时容器。
 */
internal fun historySearchMatches(
    normalizedQuery: String,
    first: String?,
    second: String? = null,
): Boolean {
    if (normalizedQuery.isEmpty()) return true
    return first?.contains(normalizedQuery, ignoreCase = true) == true ||
        second?.contains(normalizedQuery, ignoreCase = true) == true
}

/**
 * 关键词已归一化时的本机过滤：账号隔离在过滤入口再兜一次底，避免切换账号时读到旧快照。
 * 返回新列表，不修改原始快照，原顺序保持不变以复用日期分组。
 */
internal fun filterLocalHistoryNormalized(
    items: List<LocalHistoryItem>,
    normalizedQuery: String,
    account: String? = null,
): List<LocalHistoryItem> =
    items.filter { item ->
        (account == null || item.mAccount == account) &&
            historySearchMatches(normalizedQuery, item.mName, item.mChapterName)
    }

/**
 * 云端搜索字段缓存：按当前快照保存编码修复后的章节名。
 *
 * 章节编码修复开销高，只有关键词非空且书名、原始章节名都未命中时才执行；
 * 结果按快照内的条目下标缓存，后续按键直接复用，不修改原始列表。
 * 缓存数组以 null 表示尚未解码、空串表示无需解码或解码结果为空，避免额外的标记数组。
 */
internal class HistoryCloudSearchCache<T>(
    private val items: List<T>,
    private val nameOf: (T) -> String?,
    private val chapterOf: (T) -> String?,
    private val decodeChapter: (String) -> String,
) {
    private val decodedChapters = arrayOfNulls<String>(items.size)

    fun filter(normalizedQuery: String): List<T> {
        if (normalizedQuery.isEmpty()) return items
        return items.filterIndexed { index, item ->
            historySearchMatches(normalizedQuery, nameOf(item), chapterOf(item)) ||
                historySearchMatches(normalizedQuery, decodedChapter(index))
        }
    }

    private fun decodedChapter(index: Int): String {
        val cached = decodedChapters[index]
        if (cached != null) return cached
        val raw = chapterOf(items[index])
        val decoded = if (raw.isNullOrEmpty()) "" else decodeChapter(raw)
        decodedChapters[index] = decoded
        return decoded
    }
}
