package com.crow.module_book.reader.novel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.crow.base.tools.extensions.baseMMKV

internal const val NOVEL_INFO_TIME = 1
internal const val NOVEL_INFO_BATTERY = 2
internal const val NOVEL_INFO_CHAPTER = 4
internal const val NOVEL_INFO_PROGRESS = 8
internal const val NOVEL_INFO_ALL =
    NOVEL_INFO_TIME or NOVEL_INFO_BATTERY or NOVEL_INFO_CHAPTER or NOVEL_INFO_PROGRESS
internal const val NOVEL_INFO_DEFAULT = NOVEL_INFO_CHAPTER or NOVEL_INFO_PROGRESS

/** 小说顶栏信息使用独立新键，避免与漫画信息栏的持久化状态互相覆盖。 */
private const val NOVEL_INFO_STORAGE_KEY = "B-NOVEL-INFO-OPTIONS"

/** 只保留已知位，避免异常或旧数据中的未知位影响显示状态。 */
internal fun normalizeNovelInfoMask(raw: Int): Int = raw and NOVEL_INFO_ALL

/** 切换已知位并屏蔽未知位；传入 0 或仅含未知位时保持原状态。 */
internal fun toggleNovelInfoFlag(
    mask: Int,
    flag: Int,
): Int {
    val safeMask = normalizeNovelInfoMask(mask)
    val safeFlag = normalizeNovelInfoMask(flag)
    return if (safeFlag == 0) safeMask else safeMask xor safeFlag
}

/** 仅在掩码包含 flag 中的已知位时返回 true。 */
internal fun isNovelInfoEnabled(
    mask: Int,
    flag: Int,
): Boolean = (normalizeNovelInfoMask(mask) and normalizeNovelInfoMask(flag)) != 0

private fun readStoredMask(): Int = normalizeNovelInfoMask(baseMMKV.getInt(NOVEL_INFO_STORAGE_KEY, NOVEL_INFO_DEFAULT))

internal object NovelInfoOptions {
    const val TIME = NOVEL_INFO_TIME
    const val BATTERY = NOVEL_INFO_BATTERY
    const val CHAPTER = NOVEL_INFO_CHAPTER
    const val PROGRESS = NOVEL_INFO_PROGRESS

    /** 当前显示项掩码；Compose 状态让设置页与后续读取方保持同步。 */
    var mask: Int by mutableIntStateOf(readStoredMask())
        private set

    fun enabled(flag: Int): Boolean = isNovelInfoEnabled(mask, flag)

    fun toggle(flag: Int) {
        val next = toggleNovelInfoFlag(mask, flag)
        if (next == mask) return
        mask = next
        baseMMKV.putInt(NOVEL_INFO_STORAGE_KEY, next)
    }
}
