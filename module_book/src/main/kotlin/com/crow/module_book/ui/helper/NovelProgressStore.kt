package com.crow.module_book.ui.helper

import com.crow.base.tools.extensions.baseMMKV

/**
 * 小说阅读器的章内进度。
 *
 * 按 (pathword, volumeId) 存一段 `章序号|段序号|段内偏移`：卷是阅读器的定位单位，
 * 同一个人可能同时读几本书，所以键里必须带书与卷。
 *
 * 不放进 ReaderSetting：那里是一组固定的偏好键，这里是"每个卷一条"的动态键，
 * 混进去会让偏好类变成半个数据库。也不用 Room：一条几十字的字符串，MMKV 足够，
 * 而且阅读器里每次滚动停下都要写，走数据库反而更重。
 */
object NovelProgressStore {

    private fun key(pathword: String, volumeId: String) = "N-PROGRESS-$pathword-$volumeId"

    /** 读到哪一章、哪一段、段内偏移。 */
    data class Progress(val chapterIndex: Int, val paragraphIndex: Int, val offset: Int)

    fun save(pathword: String, volumeId: String, progress: Progress) {
        if (pathword.isEmpty() || volumeId.isEmpty()) return
        baseMMKV.putString(
            key(pathword, volumeId),
            "${progress.chapterIndex}|${progress.paragraphIndex}|${progress.offset}",
        )
    }

    fun load(pathword: String, volumeId: String): Progress? {
        if (pathword.isEmpty() || volumeId.isEmpty()) return null
        val raw = baseMMKV.getString(key(pathword, volumeId), "") ?: return null
        if (raw.isEmpty()) return null
        val parts = raw.split('|')
        if (parts.size != 3) return null
        val chapter = parts[0].toIntOrNull() ?: return null
        val paragraph = parts[1].toIntOrNull() ?: return null
        val offset = parts[2].toIntOrNull() ?: return null
        return Progress(chapter, paragraph, offset)
    }

    fun clear(pathword: String, volumeId: String) {
        baseMMKV.removeValueForKey(key(pathword, volumeId))
    }
}
