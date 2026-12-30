package com.crow.module_book.reader.canvas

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

    @Test
    fun progressIsNotRepeatedWhenListIndicesChange() {
        val tracker = ComicCanvasProgressTracker()
        assertTrue(tracker.update(2, 3, -12, 40))
        assertFalse(tracker.update(2, 3, -12, 40))
        assertTrue(tracker.update(2, 3, -13, 41))
        assertTrue(tracker.update(3, 1, 0, 0))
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
