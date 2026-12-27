package com.crow.module_book.ui.helper

import com.crow.module_book.reader.novel.NovelLocation

/** 进度存储的纯数据记录，隔离 MMKV 以便做纯 Kotlin 编解码测试。 */
data class NovelProgressRecord(
    val chapterIndex: Int,
    val index: Int,
    val offset: Int,
    val mode: Int,
    val location: NovelLocation? = null,
    val atEnd: Boolean = index == NovelProgressCodec.AT_END,
    val updatedAt: Long? = null,
)

/**
 * 小说进度的键与值编解码。
 *
 * 旧游客键仍可按书和卷读取，新游客键使用长度前缀，方便备份时无歧义地拆分。
 * 三段和四段保留旧的条目或页码。六段附带段落与字符位置，七段再附加更新时间。
 * 时间戳存在但没有原文位置时，用两个 -1 占位。位置为 -1 仍表示跳到章末。
 */
object NovelProgressCodec {
    /** 阅读模式：决定「位置」字段怎么解释。 */
    const val MODE_SCROLL = 0
    const val MODE_PAGED = 1

    /** 「该章末尾」哨兵。 */
    const val AT_END = -1

    fun prefix(account: String): String = if (account.isEmpty()) "N-PROGRESS-" else "N2:" + account.length + ":" + account + ":"

    fun key(
        account: String,
        pathword: String,
        volumeId: String,
    ): String {
        val suffix =
            if (account.isEmpty()) {
                "$pathword-$volumeId"
            } else {
                pathword.length.toString() + ":" + pathword + ":" + volumeId
            }
        return prefix(account) + suffix
    }

    fun encode(record: NovelProgressRecord): String {
        val base = "${record.chapterIndex}|${record.index}|${record.offset}|${record.mode}"
        val location = record.location?.takeUnless { record.atEnd || record.index == AT_END }
        val anchor = location?.let { "|${it.paragraphIndex}|${it.charOffset}" }
        return if (record.updatedAt != null) {
            base + (anchor ?: "|-1|-1") + "|${record.updatedAt}"
        } else {
            base + anchor.orEmpty()
        }
    }

    fun decode(raw: String): NovelProgressRecord? {
        val parts = raw.split('|', limit = 8)
        if (parts.size != 3 && parts.size != 4 && parts.size != 6 && parts.size != 7) return null
        val chapter = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val index = parts[1].toIntOrNull()?.takeIf { it >= AT_END } ?: return null
        val offset = parts[2].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val stamped = parts.size == 7
        val mode = parts.getOrNull(3)?.toIntOrNull() ?: if (stamped) return null else MODE_SCROLL
        if (mode !in MODE_SCROLL..MODE_PAGED) return null
        val time = if (stamped) parts[6].toLongOrNull()?.takeIf { it >= 0 } ?: return null else null
        val paragraph = parts.getOrNull(4)?.toIntOrNull()
        val character = parts.getOrNull(5)?.toIntOrNull()
        val location =
            when {
                index != AT_END && paragraph != null && character != null && paragraph >= 0 && character >= 0 ->
                    NovelLocation(chapter, paragraph, character)
                // 旧版六段记录的原文位置不可用时仍能按页码定位。新备份必须两项都有效或都缺省。
                stamped && (paragraph != -1 || character != -1) -> return null
                else -> null
            }
        return NovelProgressRecord(chapter, index, offset, mode, location, updatedAt = time)
    }
}
