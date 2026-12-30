package com.crow.mangax.tools

import androidx.compose.runtime.mutableIntStateOf

/**
 * 真实目录末页索引：按作品保存最近一页完整目录的标题副本，供书架计算最新章与已读章的实际间隔。
 *
 * 只保留最近录入的 16 本作品，不保存原始列表、页面、账号或个人信息。
 */
public object ChapterUpdateIndex {
    private const val MAX_BOOKS = 16
    private const val MAX_PAGE_SIZE = 256
    private const val MAX_TITLE_LENGTH = 256

    private val revisionState = mutableIntStateOf(0)
    private val entries = LinkedHashMap<Key, List<String>>()

    /** 录入内容发生实际变化时递增，让同屏书架可以观察并刷新。 */
    public val revision: Int
        get() = revisionState.intValue

    /**
     * 按作品身份返回最新标题与已读标题之间的实际间隔。
     *
     * 最新标题必须恰是已记录目录的最后一项，已读标题必须位于它之前，否则返回 null。
     */
    public fun count(
        isComic: Boolean,
        pathword: String,
        latest: String,
        read: String,
    ): Int? {
        if (pathword.isBlank() || latest.isBlank() || read.isBlank()) return null
        val titles = entries[Key(isComic, pathword)] ?: return null
        if (titles.last() != latest) return null
        val readIndex = titles.indexOf(read)
        if (readIndex < 0 || readIndex >= titles.lastIndex) return null
        return titles.lastIndex - readIndex
    }

    /**
     * 录入一次真实目录响应。
     *
     * 只接受连续末页且本次条数不超过 256 的目录；[name] 返回 null 表示条目不属于当前作品或分组，
     * 整页拒绝，避免混入其他目录。接受后只保存标题副本，不跨页拼接，也不持有原始条目。
     */
    public fun <T> record(
        isComic: Boolean,
        pathword: String,
        offset: Int,
        total: Int?,
        items: List<T>,
        name: (T) -> String?,
    ): Boolean {
        if (pathword.isBlank() || total == null || offset < 0 || total < 0) return false
        val size = items.size
        if (size == 0 || size > MAX_PAGE_SIZE) return false
        if (offset.toLong() + size.toLong() != total.toLong()) return false

        val titles = ArrayList<String>(size)
        val seen = HashSet<String>(size)
        for (item in items) {
            val title = name(item) ?: return false
            if (title.isBlank() || title.length > MAX_TITLE_LENGTH) return false
            if (!seen.add(title)) return false
            titles.add(title)
        }
        if (isObviousDescending(titles)) return false

        val key = Key(isComic, pathword)
        val old = entries.remove(key)
        if (old == null) {
            if (entries.size >= MAX_BOOKS) entries.remove(entries.keys.first())
            bumpRevision()
        } else if (old != titles) {
            bumpRevision()
        }
        // 统一在移除后写回，既更新最近使用顺序，也避免重复写入分支。
        entries[key] = titles
        return true
    }

    private fun bumpRevision() {
        revisionState.intValue = revisionState.intValue + 1
    }

    /**
     * 来源目录应为旧到新；只有可识别的单一数字序号整体不升且至少有一次下降时，才视为明显逆序。
     * 番外等没有单一数字序号的标题不参与判断，避免臆测复杂的方向规则。
     */
    private fun isObviousDescending(titles: List<String>): Boolean {
        var previous: Long? = null
        var decreased = false
        for (title in titles) {
            val current = ordinalOf(title) ?: continue
            val last = previous
            if (last == null) {
                previous = current
                continue
            }
            if (last < current) return false
            if (last > current) decreased = true
            previous = current
        }
        return decreased
    }

    // 直接遍历字符统计数字段，避免为每个标题构造匹配列表或临时字符串。
    private fun ordinalOf(title: String): Long? {
        var value = 0L
        var found = false
        var inDigits = false
        for (ch in title) {
            if (ch in '0'..'9') {
                if (!inDigits) {
                    if (found) return null
                    found = true
                    inDigits = true
                }
                val digit = ch - '0'
                // 超出 Long 范围时与原解析一致，视为没有可用序号。
                if (value > (Long.MAX_VALUE - digit) / 10) return null
                value = value * 10 + digit
            } else {
                inDigits = false
            }
        }
        return if (found) value else null
    }

    private data class Key(
        val isComic: Boolean,
        val pathword: String,
    )
}
