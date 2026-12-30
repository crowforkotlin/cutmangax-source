package com.crow.module_book.ui.helper

import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.reader.novel.NovelLocation

/** 卷内位置按账号隔离。旧记录仅含列表下标或页码，首次定位成功后补上原文坐标。 */
object NovelProgressStore {
    /** 阅读模式：决定「位置」字段怎么解释。 */
    const val MODE_SCROLL = NovelProgressCodec.MODE_SCROLL
    const val MODE_PAGED = NovelProgressCodec.MODE_PAGED

    /**
     * 「该章末尾」哨兵：位置字段取这个值时表示要落到本章最后一页（滚动模式是最后一段）。
     * 往回翻章时用它，读者是从下一章开头退回来的，自然想接着上一章的结尾往下读。
     */
    const val AT_END = NovelProgressCodec.AT_END

    // 保留旧游客键。新键用长度区分账号和作品名中的分隔符。
    internal fun key(
        account: String,
        pathword: String,
        volumeId: String,
    ): String = NovelProgressCodec.key(account, pathword, volumeId)

    data class Progress(
        val chapterIndex: Int,
        val index: Int,
        val offset: Int,
        val mode: Int,
        val location: NovelLocation? = null,
        val updatedAt: Long = 0L,
    ) {
        val isAtEnd: Boolean get() = index == AT_END
    }

    data class Entry(
        val account: String,
        val pathword: String,
        val volumeId: String,
        val progress: Progress,
    )

    // 新的游客记录也带长度，避免书名和卷号同时包含连字符时无法拆分。
    private fun recordKey(
        account: String,
        pathword: String,
        volumeId: String,
    ) = "N2:${account.length}:$account:${pathword.length}:$pathword:$volumeId"

    internal fun parseKey(raw: String): Triple<String, String, String>? {
        if (!raw.startsWith("N2:")) return null
        var cursor = 3

        fun field(): String? {
            val split = raw.indexOf(':', cursor)
            if (split < cursor) return null
            val length = raw.substring(cursor, split).toIntOrNull() ?: return null
            cursor = split + 1
            if (length < 0 || length >= raw.length - cursor || raw[cursor + length] != ':') return null
            val value = raw.substring(cursor, cursor + length)
            cursor += length + 1
            return value
        }
        val account = field() ?: return null
        val path = field()?.takeIf { it.isNotBlank() } ?: return null
        val volume = raw.substring(cursor).takeIf { it.isNotBlank() } ?: return null
        return Triple(account, path, volume)
    }

    @Synchronized
    fun clearAccount(account: String) {
        val start = NovelProgressCodec.prefix(account)
        baseMMKV
            .allKeys()
            ?.filter { it.startsWith(start) || (account.isEmpty() && it.startsWith("N2:0::")) }
            ?.forEach { baseMMKV.removeValueForKey(it) }
    }

    /** 清除单本历史时也要覆盖新旧两种游客键。 */
    @Synchronized
    fun clearBook(
        account: String,
        pathword: String,
        guestPaths: List<String> = emptyList(),
    ) {
        if (pathword.isBlank()) return
        // 旧键没有长度字段，删除 book 时不能连带删掉同一书架上 book-2 的记录。
        val longerPaths = guestPaths.filter { it.startsWith("$pathword-") }
        baseMMKV
            .allKeys()
            ?.filter { matchesBook(it, account, pathword, longerPaths) }
            ?.forEach { baseMMKV.removeValueForKey(it) }
    }

    /**
     * 批量清除多本历史时只读取一次全部键。
     *
     * 完整游客路径参与旧键前缀保护，确保只清理被选中的路径且不误删更长前缀或其它账号。
     */
    @Synchronized
    fun clearBooks(
        account: String,
        pathwords: List<String>,
        guestPaths: List<String> = emptyList(),
    ) {
        val targets = pathwords.filter { it.isNotBlank() }
        if (targets.isEmpty()) return
        val keys = baseMMKV.allKeys().orEmpty().toList()
        matchedBookKeys(keys, account, targets, guestPaths)
            .forEach { baseMMKV.removeValueForKey(it) }
    }

    /** 复用单条匹配规则筛出批量待清理键，供存储清理与纯单测共用。 */
    internal fun matchedBookKeys(
        keys: List<String>,
        account: String,
        pathwords: Collection<String>,
        guestPaths: List<String>,
    ): List<String> {
        val targets = pathwords.filter { it.isNotBlank() }.toSet()
        if (targets.isEmpty()) return emptyList()
        // 旧游客键没有长度字段，先按连字符位置取最长已知路径，避免 book 误删 book-2。
        val legacyGuestPrefix = if (account.isEmpty()) key("", "", "").removeSuffix("-") else null
        val knownPaths = mutableSetOf<String>()
        if (legacyGuestPrefix != null) {
            knownPaths.addAll(targets)
            guestPaths.filterTo(knownPaths) { it.isNotBlank() }
        }
        val result = mutableListOf<String>()
        for (raw in keys) {
            if (raw.startsWith("N2:")) {
                // 新键只需解析一次，再按账号和已选目标集合常数时间判断。
                val (owner, path, _) = parseKey(raw) ?: continue
                if (owner == account && path in targets) result += raw
                continue
            }
            // 非 N2 键不调用 parseKey，且仅空账号匹配旧游客键。
            if (legacyGuestPrefix == null || !raw.startsWith(legacyGuestPrefix)) continue
            val suffix = raw.substring(legacyGuestPrefix.length)
            var hyphen = suffix.lastIndexOf('-')
            while (hyphen >= 0) {
                val path = suffix.substring(0, hyphen)
                if (path in knownPaths) {
                    if (path in targets) result += raw
                    break
                }
                hyphen = if (hyphen == 0) -1 else suffix.lastIndexOf('-', hyphen - 1)
            }
        }
        return result
    }

    internal fun matchesBook(
        raw: String,
        account: String,
        pathword: String,
        longerPaths: List<String> = emptyList(),
    ): Boolean {
        if (account.isEmpty() && raw.startsWith(key("", pathword, ""))) {
            return longerPaths.none { raw.startsWith(key("", it, "")) }
        }
        val (owner, path) = parseKey(raw) ?: return false
        return owner == account && path == pathword
    }

    internal fun encode(progress: Progress): String =
        with(progress) {
            NovelProgressCodec.encode(NovelProgressRecord(chapterIndex, index, offset, mode, location, updatedAt = updatedAt))
        }

    internal fun decode(raw: String?): Progress? {
        val record = NovelProgressCodec.decode(raw ?: return null) ?: return null
        return with(record) { Progress(chapterIndex, index, offset, mode, location, updatedAt ?: 0L) }
    }

    /** 编解码往返必须完全一致，避免恢复时写入无法还原的进度记录。 */
    fun isValid(progress: Progress): Boolean = decode(encode(progress)) == progress

    @Synchronized
    fun save(
        pathword: String,
        volumeId: String,
        progress: Progress,
        account: String,
    ) {
        if (pathword.isBlank() || volumeId.isBlank()) return
        val stamped = progress.copy(updatedAt = System.currentTimeMillis())
        baseMMKV.putString(recordKey(account, pathword, volumeId), encode(stamped))
    }

    fun load(
        pathword: String,
        volumeId: String,
        account: String,
    ): Progress? {
        if (pathword.isBlank() || volumeId.isBlank()) return null
        val stored = decode(baseMMKV.getString(recordKey(account, pathword, volumeId), null))
        if (stored != null || account.isNotEmpty()) return stored
        return decode(baseMMKV.getString(key(account, pathword, volumeId), null))
    }

    /** 旧游客键中的连字符可能属于书名或卷号，因此只使用已知的书目配对。 */
    fun entries(legacyGuestVolumes: List<Pair<String, String>> = emptyList()): List<Entry> {
        val keys = baseMMKV.allKeys().orEmpty().toList()
        return collectEntries(keys, legacyGuestVolumes) { raw -> baseMMKV.getString(raw, null) }
    }

    internal fun collectEntries(
        keys: List<String>,
        legacyGuestVolumes: List<Pair<String, String>>,
        read: (String) -> String?,
    ): List<Entry> {
        val records = mutableMapOf<Triple<String, String, String>, Entry>()
        for (raw in keys) {
            val id = parseKey(raw) ?: continue
            val progress = decode(read(raw)) ?: continue
            records[id] = Entry(id.first, id.second, id.third, progress)
        }
        val known = legacyGuestVolumes.distinct().groupBy { (path, volume) -> key("", path, volume) }
        for ((raw, matches) in known) {
            val (path, volume) = matches.singleOrNull() ?: continue
            val id = Triple("", path, volume)
            if (id in records || path.isBlank() || volume.isBlank()) continue
            val progress = decode(read(raw)) ?: continue
            records[id] = Entry("", path, volume, progress)
        }
        return records.values.toList()
    }

    internal fun newerThanLocal(
        incoming: Progress,
        local: Progress?,
        onlyMissing: Boolean = false,
    ): Boolean {
        // 先校验编码往返，无效候选不能写入或覆盖本机记录。
        if (!isValid(incoming)) return false
        if (local == null) return true
        // 仅补缺模式保留本机已有记录（含旧游客键回退结果）。
        if (onlyMissing) return false
        // 无时间戳的旧位置只用于填补空白，不能覆盖本机已经存在的记录。
        return local.updatedAt > 0 && incoming.updatedAt > local.updatedAt
    }

    @Synchronized
    fun merge(
        entry: Entry,
        onlyMissing: Boolean = false,
        decision: ((Progress?) -> Boolean)? = null,
    ): Boolean {
        val (account, path, volume, progress) = entry
        if (path.isBlank() || volume.isBlank()) return false
        val local = load(path, volume, account)
        if (decision != null && !isValid(progress)) return false
        if (!(decision?.invoke(local) ?: newerThanLocal(progress, local, onlyMissing))) return false
        baseMMKV.putString(recordKey(account, path, volume), encode(progress))
        return true
    }

    fun clear(
        pathword: String,
        volumeId: String,
        account: String = MangaXPreferencesConfig.mCopyName,
    ) {
        baseMMKV.removeValueForKey(recordKey(account, pathword, volumeId))
        if (account.isEmpty()) baseMMKV.removeValueForKey(key(account, pathword, volumeId))
    }
}
