package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelChapterListLogicTest {
    @Test
    fun searchTrimsQueryAndIgnoresCase() {
        val chapters = listOf("Alpha", "Beta", "alpha two")
        val entries = NovelChapterListLogic.buildEntries(chapters)
        val result = NovelChapterListLogic.filterAndSort(entries, "  ALPHA  ", descending = false)
        assertEquals(listOf(0, 2), result.map { it.originalIndex })
    }

    @Test
    fun searchMatchesOriginalChapterNumber() {
        val chapters = listOf("序章", "第二章", "第三章", "番外")
        val entries = NovelChapterListLogic.buildEntries(chapters)
        val result = NovelChapterListLogic.filterAndSort(entries, " 3 ", descending = false)
        assertEquals(listOf(2), result.map { it.originalIndex })
        assertEquals(listOf(3), result.map { it.displayNumber })
    }

    @Test
    fun duplicateTitlesKeepOriginalIndicesAndSortOrder() {
        val chapters = listOf("同名", "同名", "同名")
        val entries = NovelChapterListLogic.buildEntries(chapters)
        val descending = NovelChapterListLogic.filterAndSort(entries, "同名", descending = true)
        assertEquals(listOf(2, 1, 0), descending.map { it.originalIndex })
        assertEquals(listOf(3, 2, 1), descending.map { it.displayNumber })
        assertEquals(1, NovelChapterListLogic.positionOf(descending, 1))
    }

    @Test
    fun filteredDescendingListMapsOriginalNumberAndPosition() {
        val chapters = listOf("Target", "Other", "Target", "target end")
        val entries = NovelChapterListLogic.buildEntries(chapters)
        val result = NovelChapterListLogic.filterAndSort(entries, " target ", descending = true)
        assertEquals(listOf(3, 2, 0), result.map { it.originalIndex })
        assertEquals(listOf(4, 3, 1), result.map { it.displayNumber })
        assertEquals(1, NovelChapterListLogic.positionOf(result, 2))
        assertEquals(-1, NovelChapterListLogic.positionOf(result, 1))
    }

    @Test
    fun blankQueryKeepsAllChaptersAndEmptyResultIsHandled() {
        val chapters = listOf("A", "B")
        val entries = NovelChapterListLogic.buildEntries(chapters)
        val all = NovelChapterListLogic.filterAndSort(entries, "   ", descending = false)
        assertEquals(listOf(0, 1), all.map { it.originalIndex })
        val none = NovelChapterListLogic.filterAndSort(entries, "missing", descending = true)
        assertTrue(none.isEmpty())
        assertEquals(-1, NovelChapterListLogic.positionOf(none, 0))
    }

    @Test
    fun descendingWithoutFilterReversesOriginalOrder() {
        val chapters = listOf("一", "二", "三")
        val entries = NovelChapterListLogic.buildEntries(chapters)
        val result = NovelChapterListLogic.filterAndSort(entries, "", descending = true)
        assertEquals(listOf(2, 1, 0), result.map { it.originalIndex })
        assertEquals(0, NovelChapterListLogic.positionOf(result, 2))
    }

    @Test
    fun numericQueryMatchesOnlyCanonicalChapterNumber() {
        val entries = NovelChapterListLogic.buildEntries(listOf("序章", "第二章", "第三章", "第03章"))
        val canonical = NovelChapterListLogic.filterAndSort(entries, " 3 ", descending = false)
        assertEquals(listOf(2, 3), canonical.map { it.originalIndex })
        val leadingZero = NovelChapterListLogic.filterAndSort(entries, "03", descending = false)
        assertEquals(listOf(3), leadingZero.map { it.originalIndex })
        val plusSign = NovelChapterListLogic.filterAndSort(entries, "+3", descending = false)
        assertTrue(plusSign.isEmpty())
    }

    @Test
    fun entriesAreBuiltOnceAndReusedAcrossQueryAndSortChanges() {
        val entries = NovelChapterListLogic.buildEntries(listOf("Alpha", "Beta", "Alpha Two"))
        val filtered = NovelChapterListLogic.filterAndSort(entries, "alpha", descending = false)
        val descending = NovelChapterListLogic.filterAndSort(entries, "alpha", descending = true)
        assertEquals(listOf(0, 2), filtered.map { it.originalIndex })
        assertEquals(listOf(2, 0), descending.map { it.originalIndex })
        assertSame(entries[0], filtered[0])
        assertEquals(listOf(0, 1, 2), entries.map { it.originalIndex })
        assertEquals(listOf(1, 2, 3), entries.map { it.displayNumber })
    }
}
