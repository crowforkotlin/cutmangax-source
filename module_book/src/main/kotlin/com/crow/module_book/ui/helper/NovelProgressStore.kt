package com.crow.module_book.ui.helper

import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.MangaXPreferencesConfig

/**
 * 小说阅读器的章内进度。
 *
 * 按 (account, pathword, volumeId) 存一段 `章序号|位置|偏移|模式`：卷是阅读器的定位单位，
 * 同一个人可能同时读几本书，所以键里必须带书与卷。
 *
 * 第四段是阅读模式（0 滚动 / 1 逐页）：滚动模式的位置是「段序号 + 段内偏移」，
 * 逐页模式的位置是「页号」，两者含义不同，换模式后必须按各自的字段解释，
 * 否则用滚动模式的段序号去当页号会落到错误的位置。旧数据只有三段，按滚动模式处理。
 *
 * 不放进 ReaderSetting：那里是一组固定的偏好键，这里是"每个卷一条"的动态键，
 * 混进去会让偏好类变成半个数据库。也不用 Room：一条几十字的字符串，MMKV 足够，
 * 而且阅读器里每次滚动停下都要写，走数据库反而更重。
 */
object NovelProgressStore {
    /** 阅读模式：决定「位置」字段怎么解释。 */
    const val MODE_SCROLL = 0
    const val MODE_PAGED = 1

    /**
     * 「该章末尾」哨兵：位置字段取这个值时表示要落到本章最后一页（滚动模式是最后一段）。
     * 往回翻章时用它，读者是从下一章开头退回来的，自然想接着上一章的结尾往下读。
     */
    const val AT_END = -1

    // 保留旧游客键。新键用长度区分账号和作品名中的分隔符。
    private fun prefix(account: String) = if (account.isEmpty()) "N-PROGRESS-" else "N2:" + account.length + ":$account:"

    internal fun key(
        account: String,
        pathword: String,
        volumeId: String,
    ): String {
        val suffix = if (account.isEmpty()) "$pathword-$volumeId" else pathword.length.toString() + ":$pathword:$volumeId"
        return prefix(account) + suffix
    }

    fun clearAccount(account: String) {
        val start = prefix(account)
        baseMMKV.allKeys()?.filter { it.startsWith(start) }?.forEach { baseMMKV.removeValueForKey(it) }
    }

    /** 读到哪一章、哪个位置（滚动=段序号 / 逐页=页号）、段内偏移、模式。 */
    data class Progress(
        val chapterIndex: Int,
        val index: Int,
        val offset: Int,
        val mode: Int,
    )

    fun save(
        pathword: String,
        volumeId: String,
        progress: Progress,
        account: String,
    ) {
        if (pathword.isEmpty() || volumeId.isEmpty()) return
        baseMMKV.putString(
            key(account, pathword, volumeId),
            "${progress.chapterIndex}|${progress.index}|${progress.offset}|${progress.mode}",
        )
    }

    fun load(
        pathword: String,
        volumeId: String,
        account: String,
    ): Progress? {
        if (pathword.isEmpty() || volumeId.isEmpty()) return null
        val raw = baseMMKV.getString(key(account, pathword, volumeId), "") ?: return null
        if (raw.isEmpty()) return null
        val parts = raw.split('|')
        if (parts.size < 3) return null
        val chapter = parts[0].toIntOrNull() ?: return null
        val index = parts[1].toIntOrNull() ?: return null
        val offset = parts[2].toIntOrNull() ?: return null
        val mode = parts.getOrNull(3)?.toIntOrNull() ?: MODE_SCROLL
        return Progress(chapter, index, offset, mode)
    }

    fun clear(
        pathword: String,
        volumeId: String,
        account: String = MangaXPreferencesConfig.mCopyName,
    ) {
        baseMMKV.removeValueForKey(key(account, pathword, volumeId))
    }
}
