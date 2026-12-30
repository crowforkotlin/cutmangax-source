package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelInfoOptionsTest {
    @Test
    fun defaultOnlyEnablesChapterAndProgress() {
        assertEquals(NOVEL_INFO_CHAPTER or NOVEL_INFO_PROGRESS, NOVEL_INFO_DEFAULT)
        assertFalse(isNovelInfoEnabled(NOVEL_INFO_DEFAULT, NOVEL_INFO_TIME))
        assertFalse(isNovelInfoEnabled(NOVEL_INFO_DEFAULT, NOVEL_INFO_BATTERY))
        assertTrue(isNovelInfoEnabled(NOVEL_INFO_DEFAULT, NOVEL_INFO_CHAPTER))
        assertTrue(isNovelInfoEnabled(NOVEL_INFO_DEFAULT, NOVEL_INFO_PROGRESS))
    }

    @Test
    fun readMaskDropsUnknownBits() {
        assertEquals(NOVEL_INFO_ALL, normalizeNovelInfoMask(-1))
        assertEquals(
            NOVEL_INFO_TIME or NOVEL_INFO_PROGRESS,
            normalizeNovelInfoMask(0x100 or NOVEL_INFO_TIME or NOVEL_INFO_PROGRESS),
        )
        assertEquals(0, normalizeNovelInfoMask(0x7FFFFFF0))
    }

    @Test
    fun toggleFlipsSingleFlagAndIgnoresUnknownBits() {
        val initial = NOVEL_INFO_DEFAULT
        val withoutChapter = toggleNovelInfoFlag(initial, NOVEL_INFO_CHAPTER)
        assertFalse(isNovelInfoEnabled(withoutChapter, NOVEL_INFO_CHAPTER))
        assertTrue(isNovelInfoEnabled(withoutChapter, NOVEL_INFO_PROGRESS))
        assertEquals(initial, toggleNovelInfoFlag(withoutChapter, NOVEL_INFO_CHAPTER))
        assertEquals(initial, toggleNovelInfoFlag(initial, 0))
        assertEquals(initial, toggleNovelInfoFlag(initial, 0x10))
    }

    @Test
    fun toggleMasksUnknownBitsBeforeWriting() {
        val toggled = toggleNovelInfoFlag(0x10 or NOVEL_INFO_TIME, NOVEL_INFO_BATTERY)
        assertEquals(NOVEL_INFO_TIME or NOVEL_INFO_BATTERY, toggled)
        // 已知位全开时异或同一掩码会全部翻转，从未知位屏蔽后的 0 状态回到全关
        val allOff = toggleNovelInfoFlag(NOVEL_INFO_ALL, NOVEL_INFO_ALL)
        assertEquals(0, allOff)
        // 再次异或全部已知位应恢复全开，验证切换可逆
        assertEquals(NOVEL_INFO_ALL, toggleNovelInfoFlag(allOff, NOVEL_INFO_ALL))
    }

    @Test
    fun enabledChecksOnlyKnownBits() {
        assertFalse(isNovelInfoEnabled(0, NOVEL_INFO_TIME))
        assertTrue(isNovelInfoEnabled(NOVEL_INFO_ALL, NOVEL_INFO_BATTERY))
        assertFalse(isNovelInfoEnabled(0x10, 0x10))
        assertFalse(isNovelInfoEnabled(NOVEL_INFO_ALL, 0x10))
    }

    @Test
    fun flagsAreDistinctPowersOfTwo() {
        assertEquals(1, NOVEL_INFO_TIME)
        assertEquals(2, NOVEL_INFO_BATTERY)
        assertEquals(4, NOVEL_INFO_CHAPTER)
        assertEquals(8, NOVEL_INFO_PROGRESS)
        assertEquals(15, NOVEL_INFO_ALL)
    }
}
