package com.crow.module_book.ui.helper

import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.reader.novel.NovelLocation

/**
 * 小说阅读器的章内进度。
 *
 * 按 (account, pathword, volumeId) 存一段 `章序号|位置|偏移|模式[|段|字符]`：卷是阅读器的
 * 定位单位，同一个人可能同时读几本书，所以键里必须带书与卷。
 *
 * 第四段是阅读模式（0 滚动 / 1 逐页）：滚动模式的位置是「条目下标 + 段内像素偏移」，
 * 逐页模式的位置是「页号」。新版本额外写入统一位置（段序号 + 原始段落字符偏移），
 * 换字号、换行高、转屏、切换双栏或切换阅读模式后都能重新定位到同一段同一行。
 * 旧数据只有三段或四段时仍按旧字段解释，键格式与账号键完全不变。
 *
 * 不放进 ReaderSetting：那里是一组固定的偏好键，这里是"每个卷一条"的动态键，
 * 混进去会让偏好类变成半个数据库。也不用 Room：一条几十字的字符串，MMKV 足够，
 * 而且阅读器里每次滚动停下都要写，走数据库反而更重。
 */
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

    fun clearAccount(account: String) {
        val start = NovelProgressCodec.prefix(account)
        baseMMKV.allKeys()?.filter { it.startsWith(start) }?.forEach { baseMMKV.removeValueForKey(it) }
    }

    /** 历史页删除单条本机记录时调用：清掉这本书在各卷上的本地进度。 */
    fun clearBook(
        account: String,
        pathword: String,
    ) {
        if (pathword.isEmpty()) return
        val start =
            if (account.isEmpty()) {
                "N-PROGRESS-$pathword-"
            } else {
                NovelProgressCodec.prefix(account) + pathword.length + ":" + pathword + ":"
            }
        baseMMKV.allKeys()?.filter { it.startsWith(start) }?.forEach { baseMMKV.removeValueForKey(it) }
    }

    /**
     * 读到哪一章、哪个位置（滚动=条目下标 / 逐页=页号）、段内偏移、模式。
     * [location] 是统一位置；旧数据没有该字段时为 null，由界面层按旧字段兼容恢复。
     */
    data class Progress(
        val chapterIndex: Int,
        val index: Int,
        val offset: Int,
        val mode: Int,
        val location: NovelLocation? = null,
    ) {
        val isAtEnd: Boolean get() = index == AT_END
    }

    fun save(
        pathword: String,
        volumeId: String,
        progress: Progress,
        account: String,
    ) {
        if (pathword.isEmpty() || volumeId.isEmpty()) return
        val record =
            NovelProgressRecord(
                chapterIndex = progress.chapterIndex,
                index = progress.index,
                offset = progress.offset,
                mode = progress.mode,
                location = progress.location,
                atEnd = progress.index == AT_END,
            )
        baseMMKV.putString(key(account, pathword, volumeId), NovelProgressCodec.encode(record))
    }

    fun load(
        pathword: String,
        volumeId: String,
        account: String,
    ): Progress? {
        if (pathword.isEmpty() || volumeId.isEmpty()) return null
        val raw = baseMMKV.getString(key(account, pathword, volumeId), "") ?: return null
        val record = NovelProgressCodec.decode(raw) ?: return null
        return Progress(
            chapterIndex = record.chapterIndex,
            index = record.index,
            offset = record.offset,
            mode = record.mode,
            location = record.location,
        )
    }

    fun clear(
        pathword: String,
        volumeId: String,
        account: String = MangaXPreferencesConfig.mCopyName,
    ) {
        baseMMKV.removeValueForKey(key(account, pathword, volumeId))
    }
}
