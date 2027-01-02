package com.crow.module_book.reader.canvas

import com.crow.module_book.model.resp.comic_page.Content
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComicSeekTest {
    private fun pages(
        chapter: Int,
        count: Int,
    ) = (1..count).map { page ->
        ComicCanvasItem.SinglePage(chapter, page, Content(mChapterPagePos = page - 1, mImageUrl = "page-$page"))
    }

    @Test
    fun reselectingPageTwoStaysOnPageTwoAfterAnotherChapterIsPrepended() {
        val chapter = pages(42, 16)
        val before = pages(41, 12)
        val items = before + chapter
        val selected = chapter[1]
        assertEquals(1, resolveComicSeekIndex(chapter, 42, 2))
        assertEquals(13, resolveComicSeekIndex(items, 42, 2))
        assertEquals(13, resolveComicAnchorIndex(items, selected.key, 1))
        assertEquals(13, resolveComicAnchorIndex(items, selected.key, 13))
        assertEquals(selected, items[resolveComicSeekIndex(items, 42, 2)!!])
    }

    @Test
    fun seekNeverFallsBackToAnotherChapterPageOrBanner() {
        val banner = ComicCanvasItem.StripBanner("start", 42, 1, "", false, false, null, false)
        val items = listOf(banner) + pages(42, 2) + pages(43, 14)
        assertEquals(1, resolveComicSeekIndex(items, 42, 1))
        assertEquals(2, resolveComicSeekIndex(items, 42, 2))
        assertNull(resolveComicSeekIndex(items, 42, 14))
        assertNull(resolveComicSeekIndex(items, 41, 2))
        assertNull(resolveComicSeekIndex(items, 42, 0))
        assertNull(resolveComicSeekIndex(items, 43, Int.MAX_VALUE))
        assertNull(resolveComicSeekIndex(listOf(banner), 42, 1))
        assertNull(resolveComicSeekIndex(emptyList(), 42, 1))
        assertEquals(2, resolveTargetIndex(items, 42, 14))
        assertEquals(1, resolveTargetIndex(items, 41, 2))
    }

    @Test
    fun seekUsesTheToolbarChapterAfterAListReplacementAndRejectsRemovedTargets() {
        val first = pages(41, 12)
        val second = pages(42, 16)
        val third = pages(43, 16)
        val selected = second[1]
        for (items in listOf(first + second, first + second + third, second + third, second)) {
            val index = requireNotNull(resolveComicSeekIndex(items, 42, 2))
            assertEquals(selected, items[index])
            assertEquals(index, resolveComicAnchorIndex(items, selected.key, index))
        }
        assertNull(resolveComicSeekIndex(first + third, 42, 2))
    }

    @Test
    fun bothPagesOfAReversedSpreadSeekTheSameSpread() {
        val pair = listOf(Content(mChapterPagePos = 2), Content(mChapterPagePos = 1))
        val spread = ComicCanvasItem.DoubleSpread(42, 2, pair, reverse = true)
        val items = pages(42, 1) + spread
        assertEquals(1, resolveComicSeekIndex(items, 42, 2))
        assertEquals(1, resolveComicSeekIndex(items, 42, 3))
        assertNull(resolveComicSeekIndex(items, 42, 4))
    }
}
