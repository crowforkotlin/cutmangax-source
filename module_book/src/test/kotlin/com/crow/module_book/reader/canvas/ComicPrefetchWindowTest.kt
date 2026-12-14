package com.crow.module_book.reader.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicPrefetchWindowTest {

    @Test
    fun forwardPrefetchPrioritizesAheadThenOneBehind() {
        assertEquals(
            listOf(3, 4, 5, 1),
            resolvePrefetchIndices(totalItems = 10, currentIndex = 2, prefetchCount = 3, isForward = true),
        )
        assertEquals(
            listOf(1, 2),
            resolvePrefetchIndices(totalItems = 10, currentIndex = 0, prefetchCount = 2, isForward = true),
        )
    }

    @Test
    fun backwardPrefetchPrioritizesBehindThenOneAhead() {
        assertEquals(
            listOf(4, 3, 2, 6),
            resolvePrefetchIndices(totalItems = 10, currentIndex = 5, prefetchCount = 3, isForward = false),
        )
        assertEquals(
            listOf(8, 7),
            resolvePrefetchIndices(totalItems = 10, currentIndex = 9, prefetchCount = 2, isForward = false),
        )
    }

    @Test
    fun zeroCountOrInvalidBoundsReturnEmpty() {
        assertTrue(resolvePrefetchIndices(totalItems = 10, currentIndex = 3, prefetchCount = 0, isForward = true).isEmpty())
        assertTrue(resolvePrefetchIndices(totalItems = 0, currentIndex = 0, prefetchCount = 2, isForward = true).isEmpty())
        assertTrue(resolvePrefetchIndices(totalItems = 5, currentIndex = 5, prefetchCount = 2, isForward = true).isEmpty())
    }

    @Test
    fun localImagePathsAreExcludedFromNetworkPrefetch() {
        assertTrue(isLocalComicImagePath("/data/user/0/com.crow.cutmangax/files/downloads/001.jpg"))
        assertTrue(isLocalComicImagePath("file:///sdcard/001.webp"))
        assertTrue(isLocalComicImagePath("content://com.crow.cutmangax.provider/page/1"))
        assertFalse(isLocalComicImagePath("https://hi77-overseas.mangafuna.xyz/comic/1.jpg.h1500x.jpg"))
    }
}
