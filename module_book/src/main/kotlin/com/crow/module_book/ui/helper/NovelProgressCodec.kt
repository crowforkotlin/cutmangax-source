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
)

/**
 * 小说进度的键与值编解码。
 *
 * 键格式与旧版完全一致：游客仍用 `N-PROGRESS-`，登录账号仍用 `N2:<账号长度>:<账号>:`，
 * 因此已有进度和按账号清理逻辑不受影响。
 *
 * 值兼容三种历史/新格式：
 * - `章|位置|偏移`：最早只有三段，按滚动模式处理；
 * - `章|位置|偏移|模式`：加入模式字段，滚动位置是条目下标+像素偏移，逐页位置是页号；
 * - `章|位置|偏移|模式|段|字符`：新增统一位置，字符偏移以原始段落为基准。
 * 章末哨兵仍用 `位置 = -1` 表示，此时不写统一位置，读回时保持章末语义。
 */
object NovelProgressCodec {
    /** 阅读模式：决定「位置」字段怎么解释。 */
    const val MODE_SCROLL = 0
    const val MODE_PAGED = 1

    /** 「该章末尾」哨兵。 */
    const val AT_END = -1

    fun prefix(account: String): String =
        if (account.isEmpty()) "N-PROGRESS-" else "N2:" + account.length + ":" + account + ":"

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
        val location = record.location
        if (location != null && record.index != AT_END && !record.atEnd) {
            return base + "|${location.paragraphIndex}|${location.charOffset}"
        }
        return base
    }

    fun decode(raw: String): NovelProgressRecord? {
        if (raw.isEmpty()) return null
        val parts = raw.split('|')
        if (parts.size < 3) return null
        val chapter = parts[0].toIntOrNull() ?: return null
        val index = parts[1].toIntOrNull() ?: return null
        val offset = parts[2].toIntOrNull() ?: return null
        val mode = parts.getOrNull(3)?.toIntOrNull() ?: MODE_SCROLL
        val atEnd = index == AT_END
        val paragraph = parts.getOrNull(4)?.toIntOrNull()
        val charOffset = parts.getOrNull(5)?.toIntOrNull()
        val location =
            if (!atEnd && paragraph != null && charOffset != null && paragraph >= 0 && charOffset >= 0) {
                NovelLocation(
                    chapterIndex = chapter,
                    paragraphIndex = paragraph,
                    charOffset = charOffset,
                )
            } else {
                null
            }
        return NovelProgressRecord(
            chapterIndex = chapter,
            index = index,
            offset = offset,
            mode = mode,
            location = location,
            atEnd = atEnd,
        )
    }
}
