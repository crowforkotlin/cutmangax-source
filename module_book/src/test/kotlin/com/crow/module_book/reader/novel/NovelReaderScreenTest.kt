package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Test

/** 测试专用可见条目，替代已移除的生产数据类。 */
private data class NovelScrollItemInfo(
    val index: Int,
    val offset: Int,
    val size: Int,
)

/** 私有适配：保留原用例的调用形态，实际复用生产泛型内联实现。 */
private fun novelScrollReadPercent(
    bodyCount: Int,
    viewportEndOffset: Int,
    canScrollForward: Boolean,
    visibleItems: List<NovelScrollItemInfo>,
): Int =
    novelScrollReadPercent(
        bodyCount = bodyCount,
        viewportEndOffset = viewportEndOffset,
        canScrollForward = canScrollForward,
        visibleItems = visibleItems,
        index = { it.index },
        offset = { it.offset },
        size = { it.size },
    )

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

    @Test
    fun outOfOrderItemsSelectLargestBodyIndex() {
        assertEquals(
            50,
            novelScrollReadPercent(
                bodyCount = 4,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(2, 200, 100), item(0, 0, 100), item(1, 100, 100)),
            ),
        )
    }

    @Test
    fun titleAtTailAndInvalidIndicesAreIgnored() {
        assertEquals(
            50,
            novelScrollReadPercent(
                bodyCount = 4,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems =
                    listOf(
                        item(1, 100, 100),
                        item(2, 200, 100),
                        item(0, 300, 100),
                        item(5, 400, 100),
                        item(-1, 500, 100),
                    ),
            ),
        )
    }

    @Test
    fun duplicateBodyIndexKeepsFirstItem() {
        assertEquals(
            33,
            novelScrollReadPercent(
                bodyCount = 1,
                viewportEndOffset = 1200,
                canScrollForward = false,
                visibleItems = listOf(item(1, 200, 3000), item(1, 0, 1000)),
            ),
        )
    }

    @Test
    fun negativeSizeLastParagraphReturnsZero() {
        assertEquals(
            0,
            novelScrollReadPercent(
                bodyCount = 2,
                viewportEndOffset = 1000,
                canScrollForward = true,
                visibleItems = listOf(item(1, 0, 100), item(2, 100, -1)),
            ),
        )
    }
}
