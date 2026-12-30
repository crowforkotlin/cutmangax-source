package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Test

class NovelSelectionRangeTest {
    @Test
    fun reverseAndEmptySelectionsUseOriginalOffsets() {
        val target = NovelParagraphTarget(7, 12, "甲乙丙丁")
        val reversed = novelSelectionRange(target.text, 3, 1)
        assertEquals("乙丙", target.text.substring(reversed.first, reversed.last + 1))
        assertEquals(NovelLocation(7, 12, 1), novelSelectionLocation(target, reversed))
        assertEquals(0 until 4, novelSelectionRange(target.text, 2, 2))
        assertEquals(0 until 0, novelSelectionRange("", 0, 0))
    }

    @Test
    fun surrogatePairsAreNeverSplit() {
        val text = "甲😀乙"
        assertEquals(1 until 3, novelSelectionRange(text, 2, 3))
        assertEquals(1 until 3, novelSelectionRange(text, 1, 2))
    }

    @Test
    fun externalActionsRejectBlankAndOversizedText() {
        fun status(text: String) = novelSelectionSendStatus(text, text.indices)
        assertEquals(NovelSelectionSendStatus.EMPTY, status("  "))
        assertEquals(NovelSelectionSendStatus.EMPTY, status(""))
        assertEquals(NovelSelectionSendStatus.READY, status("文".repeat(4000)))
        assertEquals(NovelSelectionSendStatus.TOO_LONG, status("文".repeat(4001)))
    }

    @Test
    fun bookmarkUsesSelectionOffsetAndExcerpt() {
        val target = NovelParagraphTarget(4, 9, "起始选中的内容末尾")
        val range = novelSelectionRange(target.text, 6, 2)
        val location = novelSelectionLocation(target, range)
        val selected = target.text.substring(range.first, range.last + 1)
        val paragraphs = List(9) { "" } + target.text
        assertEquals(NovelLocation(4, 9, 2), location)
        assertEquals("选中的内", selected)
        assertEquals(selected, novelBookmarkExcerpt(listOf(selected), NovelLocation(0, 0, 0)))
        assertEquals(location, location.validIn(paragraphs))
    }

    @Test
    fun doubleColumnAndContinuedParagraphKeepChapterAndRawOffsets() {
        val first = NovelBlock("\u3000\u3000原文甲乙丙", top = 0f, height = 100f, paragraphIndex = 3)
        val second = NovelBlock("\u3000\u3000原文丁戊", top = 100f, height = 100f, paragraphIndex = 4)
        val left = novelPagedSelectionTarget(8, first, true)
        val right = novelPagedSelectionTarget(8, second, true)
        val continued = novelPagedSelectionTarget(8, first, true)
        val nextChapter = novelPagedSelectionTarget(9, first, true)
        assertEquals(left, continued)
        assertEquals("原文甲乙丙", left.text)
        assertEquals(NovelLocation(8, 4, 2), novelSelectionLocation(right, novelSelectionRange(right.text, 4, 2)))
        assertEquals(NovelLocation(9, 3, 1), novelSelectionLocation(nextChapter, novelSelectionRange(nextChapter.text, 1, 3)))
    }
}
