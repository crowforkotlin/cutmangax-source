package com.crow.module_book.reader.canvas

import androidx.compose.foundation.lazy.LazyListItemInfo
import com.crow.module_book.model.resp.comic_page.Content
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicCanvasPositionTest {
    private fun page(
        chapter: Int,
        pos: Int,
    ): ComicCanvasItem = ComicCanvasItem.SinglePage(chapter, pos, Content(mImageUrl = "https://example.test/$chapter/$pos"))

    private class Row(
        override val index: Int,
        override val offset: Int,
        override val size: Int,
    ) : LazyListItemInfo {
        override val key: Any = index
        override val contentType: Any? = null
    }

    @Test
    fun progressIsNotRepeatedWhenListIndicesChange() {
        val tracker = ComicCanvasProgressTracker()
        val current = ComicCanvasProgress(2, 3, -12, 40)
        assertTrue(tracker.update(current))
        assertFalse(tracker.update(current.copy()))
        assertTrue(tracker.update(current.copy(offset = -13, percent = 41)))
        assertTrue(tracker.update(ComicCanvasProgress(3, 1, 0, 0)))
    }

    @Test
    fun cancelledTurnAndTransitionCannotMarkTheNextChapterRead() {
        val tracker = ComicCanvasProgressTracker()
        val lastPage = ComicCanvasProgress(2, 3, 0, 100)
        assertTrue(tracker.update(lastPage))
        val transition =
            ComicCanvasItem.PagerTransition(
                key = "trans_between_2_3",
                chapterId = 3,
                pagePos = 1,
                firstLabel = "",
                secondLabel = "",
                firstIsLoading = false,
                secondIsLoading = false,
                firstRetryUuid = null,
                secondRetryUuid = null,
                firstRetryIsNext = false,
                secondRetryIsNext = false,
                isVertical = false,
            )
        val sample = ComicPagerSample(index = 5, restored = true, settled = true)
        assertNull(sample.progress(transition, 5))
        val next = page(3, 1)
        assertNull(sample.copy(restored = false).progress(next, 5))
        assertNull(sample.copy(settled = false).progress(next, 5))
        assertFalse(tracker.update(checkNotNull(sample.progress(page(2, 3), 3))))
        val confirmed = checkNotNull(sample.progress(next, 5))
        assertEquals(ComicCanvasProgress(3, 1, 0, 20), confirmed)
        assertTrue(tracker.update(confirmed))
        assertFalse(tracker.update(confirmed))
    }

    @Test
    fun spreadRestoresFirstPageAndCountsItsLastActualPage() {
        val pair = listOf(Content(mChapterPagePos = 3), Content(mChapterPagePos = 4))
        val spread = ComicCanvasItem.DoubleSpread(2, 4, pair, reverse = true)
        val sample = ComicPagerSample(index = 2, restored = true, settled = true)
        assertEquals(ComicCanvasProgress(2, 4, 0, 100), sample.progress(spread, 5))
        assertNull(sample.progress(spread.copy(pages = emptyList()), 5))
    }

    @Test
    fun stripBannerAndNavigationOffsetsNeverBecomePageOffsets() {
        val end = ComicCanvasItem.StripBanner("strip_end_2", 2, 3, "", false, false, null, true)
        val start = ComicCanvasItem.StripBanner("strip_start_3", 3, 1, "", false, false, null, false)
        val nav = ComicCanvasItem.StandardNavCard("std_next_3", 3, 2, "", "next", true)
        val items = listOf(end, start, page(3, 1), page(3, 2), nav)
        val totals = mapOf(2 to 3, 3 to 2)
        val visible = listOf(Row(0, -90, 100), Row(1, 10, 90), Row(2, 100, 400), Row(3, 500, 100))
        assertEquals(ComicCanvasProgress(3, 1, 0, 50), stripCanvasProgress(items, visible, 0, 500, totals))
        assertNull(stripCanvasProgress(items, visible, 0, 100, totals))
        assertNull(stripCanvasProgress(items, listOf(Row(4, -45, 100)), 0, 50, totals))
    }

    @Test
    fun stripUsesClippedImageOffsetAndStopsPercentAtChapterBoundary() {
        val items = listOf(page(2, 2), page(2, 3), page(3, 1))
        val rows = listOf(Row(0, -200, 320), Row(1, 120, 400), Row(2, 520, 100))
        val totals = mapOf(2 to 3, 3 to 4)
        assertEquals(ComicCanvasProgress(2, 2, -180, 100), stripCanvasProgress(items, rows, -20, 600, totals))
        assertEquals(ComicCanvasProgress(2, 3, 0, 83), stripCanvasProgress(items, rows, 120, 320, totals))
        assertEquals(ComicCanvasProgress(3, 1, 0, 25), stripCanvasProgress(items, rows, 520, 620, totals))
    }

    @Test
    fun longStripImageCoveringTheCenterWinsOverAShortNeighbor() {
        val rows = listOf(Row(0, -3500, 4000), Row(1, 500, 180))
        assertEquals(0, stripCenterIndex(rows, 0, 640))
        assertEquals(1, stripCenterIndex(rows, 320, 680))
        assertNull(stripCenterIndex(emptyList(), 0, 640))
    }

    @Test
    fun staleLayoutIsRejectedAfterPrependAndTrim() {
        val pages = listOf(page(2, 1), page(2, 2), page(2, 3))
        val oldKey = pages[1].key
        val prepended = listOf(page(1, 1)) + pages
        assertFalse(comicLayoutKeyMatches(prepended, 1, oldKey))
        assertTrue(comicLayoutKeyMatches(prepended, 2, oldKey))
        val trimmed = prepended.drop(2)
        assertFalse(comicLayoutKeyMatches(trimmed, 2, oldKey))
        assertTrue(comicLayoutKeyMatches(trimmed, 0, oldKey))
        assertFalse(comicLayoutKeyMatches(trimmed, -1, oldKey))
    }

    @Test
    fun longChapterPrependAndTrimResolveAbsoluteAnchor() {
        val pages = (1..180).map { page(2, it) }
        val previous = (1..180).map { page(1, it) }
        val key = pages[80].key
        val prepended = previous + pages
        assertEquals(260, resolveComicAnchorIndex(prepended, key, 80))
        assertEquals(80, resolveComicAnchorIndex(pages, key, 260))
        assertEquals(80, resolveComicAnchorIndex(pages, key, 80))
        assertNull(resolveComicAnchorIndex(previous, key, 80))
        assertNull(resolveComicAnchorIndex(emptyList(), key, 0))
        assertNull(resolveComicAnchorIndex(pages, null, 0))
    }

    @Test
    fun viewportAnchorRetainsStripOffsetAndPagerFraction() {
        val anchor = ComicViewportAnchor()
        anchor.record("page", offset = 120)
        assertEquals(120, anchor.offset)
        anchor.record("spread", fraction = -0.25f)
        assertEquals("spread", anchor.key)
        assertEquals(-0.25f, anchor.fraction, 0f)
    }
}
