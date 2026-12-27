package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Test

/** 滚动模式阅读百分比纯函数的边界测试。 */
class NovelReaderScreenTest {
    private fun item(
        index: Int,
        offset: Int,
        size: Int,
    ) = NovelScrollItemInfo(index, offset, size)

    @Test
    fun emptyBodyReturnsZero() {
        assertEquals(
            0,
            novelScrollReadPercent(
                bodyCount = 0,
                viewportEndOffset = 1000,
                canScrollForward = false,
                visibleItems = listOf(item(0, 0, 100)),
            ),
        )
    }

    @Test
    fun notLaidOutReturnsZero() {
        assertEquals(0, novelScrollReadPercent(3, 0, false, emptyList()))
        assertEquals(0, novelScrollReadPercent(3, 1000, false, emptyList()))
        assertEquals(0, novelScrollReadPercent(3, 0, false, listOf(item(1, 0, 100))))
    }

    @Test
    fun titleOnlyReturnsZero() {
        assertEquals(
            0,
            novelScrollReadPercent(3, 1000, true, listOf(item(0, 0, 100))),
        )
        assertEquals(
            0,
            novelScrollReadPercent(3, 1000, false, listOf(item(0, 0, 100))),
        )
    }

    @Test
    fun fullyVisibleParagraphsUseBodyIndex() {
        assertEquals(
            50,
            novelScrollReadPercent(
                bodyCount = 4,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(0, 0, 100), item(1, 100, 100), item(2, 200, 100)),
            ),
        )
    }

    @Test
    fun longParagraphUsesVisibleFractionFromParagraphStart() {
        assertEquals(
            33,
            novelScrollReadPercent(
                bodyCount = 1,
                viewportEndOffset = 1200,
                canScrollForward = true,
                visibleItems = listOf(item(0, 0, 100), item(1, 200, 3000)),
            ),
        )
        assertEquals(
            75,
            novelScrollReadPercent(
                bodyCount = 1,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(1, -500, 2000)),
            ),
        )
        assertEquals(
            66,
            novelScrollReadPercent(
                bodyCount = 2,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(1, -100, 100), item(2, 0, 3000)),
            ),
        )
    }

    @Test
    fun onlyFullyReachedEndWithoutForwardScrollReturnsHundred() {
        val items = listOf(item(1, 0, 100), item(3, 200, 100))
        assertEquals(99, novelScrollReadPercent(3, 1000, true, items))
        assertEquals(100, novelScrollReadPercent(3, 1000, false, items))
    }

    @Test
    fun partialLastParagraphNeverReachesHundred() {
        assertEquals(
            75,
            novelScrollReadPercent(
                bodyCount = 2,
                viewportEndOffset = 1000,
                canScrollForward = false,
                visibleItems = listOf(item(1, 0, 100), item(2, 950, 100)),
            ),
        )
        assertEquals(
            66,
            novelScrollReadPercent(
                bodyCount = 3,
                viewportEndOffset = 1000,
                canScrollForward = false,
                visibleItems = listOf(item(1, 0, 100), item(2, 200, 100)),
            ),
        )
    }

    @Test
    fun largeBodyCountDoesNotOverflowInt() {
        assertEquals(
            50,
            novelScrollReadPercent(
                bodyCount = 100_000_000,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(50_000_000, 0, 100)),
            ),
        )
        assertEquals(
            99,
            novelScrollReadPercent(
                bodyCount = 100_000_000,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(100_000_000, 0, 100)),
            ),
        )
    }

    @Test
    fun zeroSizedLastParagraphReturnsZero() {
        assertEquals(
            0,
            novelScrollReadPercent(
                bodyCount = 2,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(1, 0, 100), item(2, 100, 0)),
            ),
        )
    }
}
