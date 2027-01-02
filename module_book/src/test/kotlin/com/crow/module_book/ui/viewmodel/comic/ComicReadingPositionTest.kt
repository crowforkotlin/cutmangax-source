package com.crow.module_book.ui.viewmodel.comic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicReadingPositionTest {
    @Test
    fun continuousOffsetsRemainExactBeforeAndAfterFlush() {
        val position = ComicReadingPosition()
        assertTrue(position.record("account", "book", "chapter", 1, 2, 0, 10L))
        val original = position.takePending()!!
        for (offset in 1..100) {
            assertTrue(position.record("account", "book", "chapter", 1, 2, -offset, 10L + offset))
        }
        assertEquals(2 to -100, position.current)
        val saved = position.takePending()!!
        assertEquals(0, original.mChapterPagePositionOffset)
        assertEquals(-100, saved.mChapterPagePositionOffset)
        assertEquals(10L, saved.mCreatedAt.time)
        assertEquals(110L, saved.mUpdatedAt.time)
        assertNull(position.takePending())
        assertFalse(position.record("account", "book", "chapter", 1, 2, -100))
        assertNull(position.takePending())
    }

    @Test
    fun seedRestoresWithoutWritingAndClearsStalePosition() {
        val position = ComicReadingPosition()
        position.record("account", "book", "chapter", 4, 5, 19, 10L)
        val first = position.takePending()
        position.record("account", "book", "chapter", 4, 6, 0, 20L)
        position.seed(first)
        assertEquals(5 to 19, position.current)
        assertNull(position.takePending())
        position.record("account", "book", "chapter", 4, 5, 20, 30L)
        assertEquals(10L, position.takePending()!!.mCreatedAt.time)
        position.seed(null)
        assertNull(position.current)
        assertNull(position.takePending())
    }

    @Test
    fun chapterAndAccountSnapshotsRemainIndependent() {
        val position = ComicReadingPosition()
        position.record("a", "book", "first", 1, 2, 3, 10L)
        val first = position.takePending()!!
        assertFalse(position.sameChapter("a", "book", "second"))
        position.record("a", "book", "second", 2, 1, 4, 20L)
        val second = position.takePending()!!
        position.record("b", "book", "second", 2, 1, 5, 30L)
        val other = position.takePending()!!
        assertEquals("first", first.mChapterUUID)
        assertEquals(3, first.mChapterPagePositionOffset)
        assertEquals("second", second.mChapterUUID)
        assertEquals(10L, second.mCreatedAt.time)
        assertEquals("b", other.mAccount)
        assertEquals(30L, other.mCreatedAt.time)
        assertNull(position.takePending())
    }
}
