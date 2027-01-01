package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class NovelDualHalfPageTest {
    private fun singles(count: Int): List<NovelPage> {
        val lines = (0 until count).map { NovelLine(it * 10f, 10f, it * 2, it * 2 + 2) }
        val block = NovelBlock("a".repeat(count * 2), 0f, count * 10f, 0, lines)
        val spans = (0 until count).map { it * 10f to (it + 1) * 10f }
        return NovelPaginationCore.buildPages(listOf(block), spans, 1)
    }

    @Test
    fun fullAndHalfStepsShareMeasuredColumns() {
        for (count in 1..6) {
            val columns = singles(count)
            val full = NovelPaginationCore.groupPages(columns, 2, false)
            val half = NovelPaginationCore.groupPages(columns, 2, true)
            assertEquals((count + 1) / 2, full.size)
            assertEquals(maxOf(1, count - 1), half.size)
            half.forEachIndexed { index, page ->
                assertSame(columns[index].columns.single(), page.columns.first())
                if (count > 1) assertSame(columns[index + 1].columns.single(), page.columns.last())
            }
            assertEquals(columns, NovelPaginationCore.groupPages(columns, 1, true))
        }
    }

    @Test
    fun groupedPagesFollowTheBoundedGeometryEntry() {
        val cache = NovelPageCache(2)
        val pages = singles(4)
        cache.put(0, "a", "layout", pages)
        val half = cache.grouped(0, "a", "layout", 2, true)
        cache.put(1, "b", "layout", singles(2))
        assertSame(half, cache.grouped(0, "a", "layout", 2, true))
        val full = cache.grouped(0, "a", "layout", 2, false)
        assertEquals(2, full.size)
        assertSame(full, cache.grouped(0, "a", "layout", 2, false))
        cache.put(2, "c", "layout", singles(2))
        assertEquals(emptyList<NovelPage>(), cache.grouped(1, "b", "layout", 2, true))
        assertSame(full, cache.grouped(0, "a", "layout", 2, false))
    }

    @Test
    fun locationAndEndRestoreChooseAVisibleSpread() {
        val half = NovelPaginationCore.groupPages(singles(4), 2, true)
        assertEquals(0, NovelPaginationCore.pageIndexForLocation(half, 0, 0))
        assertEquals(1, NovelPaginationCore.pageIndexForLocation(half, 0, 3))
        assertEquals(2, NovelPaginationCore.pageIndexForLocation(half, 0, 7))
        assertEquals(2, NovelRestoreResolver.resolvePagedPage(half, NovelRestore(0, atEnd = true), 0, 0))
        assertEquals(
            1,
            NovelRestoreResolver.resolvePagedPage(half, NovelRestore(0, NovelLocation(0, 0, 3)), 0, 0),
        )
    }

    @Test
    fun rapidTurnsAndReverseCrossChapterWithoutAnExtraStep() {
        val first = NovelPaginationCore.groupPages(singles(3), 2, true)
        val second = NovelPaginationCore.groupPages(singles(4), 2, true)
        val window = NovelPagingWindow(1, second, first, emptyList())
        val context = NovelTurnContext(window, NovelPageKey(1, 0), true, false)
        var progress = NovelTurnProgress()
        progress = progress.request(context, -1).progress
        assertEquals(NovelPageKey(0, first.lastIndex), progress.target)
        progress = progress.request(context, -1).progress
        assertEquals(NovelPageKey(0, 0), progress.target)
        progress = progress.request(context, 1).progress
        assertEquals(NovelPageKey(0, 1), progress.target)
        progress = progress.request(context, 1).progress
        assertEquals(NovelPageKey(1, 0), progress.target)
        progress = progress.request(context, 1).progress
        assertEquals(NovelPageKey(1, 1), progress.target)
    }
}
