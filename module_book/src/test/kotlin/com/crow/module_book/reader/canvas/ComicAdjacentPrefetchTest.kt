package com.crow.module_book.reader.canvas

import com.crow.module_book.model.resp.comic_page.Content
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicAdjacentPrefetchTest {
    private fun page(
        chapterId: Int,
        pagePos: Int,
        url: String = "https://example.test/$chapterId/$pagePos.jpg",
    ): ComicCanvasItem.SinglePage =
        ComicCanvasItem.SinglePage(
            chapterId = chapterId,
            pagePos = pagePos,
            content = Content(mImageUrl = url),
        )

    private fun banner(key: String): ComicCanvasItem.StripBanner =
        ComicCanvasItem.StripBanner(
            key = key,
            chapterId = 0,
            pagePos = 1,
            message = "",
            isLoading = false,
            isError = false,
            retryUuid = null,
            retryIsNext = false,
        )

    private fun transition(key: String): ComicCanvasItem.PagerTransition =
        ComicCanvasItem.PagerTransition(
            key = key,
            chapterId = 0,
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

    @Test
    fun nearEdgeCountsOnlyRealReadingScreens() {
        val items =
            listOf(
                banner("head"),
                page(1, 1),
                page(1, 2),
                page(1, 3),
                page(1, 4),
                transition("between"),
                page(2, 5),
                banner("tail"),
            )
        assertFalse(isNearComicListEdge(items, anchorIndex = 2, isForward = true))
        assertTrue(isNearComicListEdge(items, anchorIndex = 3, isForward = true))
        assertFalse(isNearComicListEdge(items, anchorIndex = 4, isForward = false))
        assertTrue(isNearComicListEdge(items, anchorIndex = 3, isForward = false))
        assertTrue(isNearComicListEdge(items, anchorIndex = 7, isForward = true))
    }

    @Test
    fun nearEdgeCountsDoubleSpreadAsOneScreenAndStaysBounded() {
        val spreads =
            listOf(
                transition("head"),
                ComicCanvasItem.DoubleSpread(1, 1, listOf(Content(mImageUrl = "https://example.test/1.jpg")), false),
                ComicCanvasItem.DoubleSpread(
                    1,
                    3,
                    listOf(
                        Content(mImageUrl = "https://example.test/2.jpg"),
                        Content(mImageUrl = "https://example.test/3.jpg"),
                    ),
                    false,
                ),
                ComicCanvasItem.DoubleSpread(
                    1,
                    5,
                    listOf(
                        Content(mImageUrl = "https://example.test/4.jpg"),
                        Content(mImageUrl = "https://example.test/5.jpg"),
                    ),
                    false,
                ),
                ComicCanvasItem.DoubleSpread(1, 7, listOf(Content(mImageUrl = "https://example.test/6.jpg")), false),
            )
        assertFalse(isNearComicListEdge(spreads, anchorIndex = 0, isForward = true))
        assertTrue(isNearComicListEdge(spreads, anchorIndex = 2, isForward = true))

        val manyBanners = List<ComicCanvasItem>(20) { banner("b$it") } + page(1, 1)
        assertFalse(isNearComicListEdge(manyBanners, anchorIndex = 0, isForward = true))
        assertTrue(isNearComicListEdge(manyBanners, anchorIndex = 0, isForward = true, maxSteps = 32))
    }

    @Test
    fun prefetchWindowSkipsNonImageItemsAndIncludesAdjacentChapterFirstScreen() {
        val items =
            listOf(
                page(1, 1, "https://example.test/1/1.jpg"),
                banner("end_1"),
                banner("start_2"),
                page(2, 1, "https://example.test/2/1.jpg"),
                page(2, 2, "https://example.test/2/2.jpg"),
            )
        val plan = ComicPrefetchPlan(isForward = true, ahead = 2, behind = 0)
        val first = collectComicPrefetchWindowUrls(items, currentIndex = 0, plan = plan, limit = 1) { it }
        assertEquals(listOf("https://example.test/2/1.jpg"), first.toList())
        val both = collectComicPrefetchWindowUrls(items, currentIndex = 0, plan = plan, limit = 2) { it }
        assertEquals(
            listOf("https://example.test/2/1.jpg", "https://example.test/2/2.jpg"),
            both.toList(),
        )
    }

    @Test
    fun prefetchWindowIncludesReverseTailScreenAtPrependEdge() {
        val items =
            listOf(
                page(1, 1, "https://example.test/1/1.jpg"),
                page(1, 2, "https://example.test/1/2.jpg"),
                banner("end_1"),
                banner("start_2"),
                page(2, 1, "https://example.test/2/1.jpg"),
            )
        val plan = ComicPrefetchPlan(isForward = false, ahead = 2, behind = 0)
        val urls = collectComicPrefetchWindowUrls(items, currentIndex = 4, plan = plan, limit = 2) { it }
        assertEquals(
            listOf("https://example.test/1/2.jpg", "https://example.test/1/1.jpg"),
            urls.toList(),
        )
    }

    @Test
    fun prefetchWindowSkipsLocalImagesAndCapsBudget() {
        val items =
            listOf(
                page(1, 1, "https://example.test/1/1.jpg"),
                transition("between"),
                page(2, 1, "/offline/2/1.jpg"),
                page(2, 2, "https://example.test/2/2.jpg"),
            )
        val plan = ComicPrefetchPlan(isForward = true, ahead = 2, behind = 0)
        val urls = collectComicPrefetchWindowUrls(items, currentIndex = 0, plan = plan, limit = 2) { it }
        assertEquals(listOf("https://example.test/2/2.jpg"), urls.toList())
    }

    @Test
    fun policyKeepsRecentDirectionAcrossListRestart() {
        val policy = ComicAdaptivePrefetchPolicy(nanoTime = { 1_000L })
        val first = policy.onCenterChanged(10, 5, 3, isForward = false, lowMemory = false)
        assertFalse(first.isEmpty)
        assertFalse(first.isForward)
        assertFalse(policy.recentDirectionForward)
        assertTrue(policy.onCenterChanged(10, 5, 3, isForward = false, lowMemory = false).isEmpty)

        policy.resetForListRestart()
        assertFalse(policy.recentDirectionForward)
        val restarted = policy.onCenterChanged(12, 5, 3, isForward = false, lowMemory = false)
        assertFalse(restarted.isEmpty)
        assertFalse(restarted.isForward)

        policy.reset()
        assertTrue(policy.recentDirectionForward)
    }

    @Test
    fun boundaryTrackerTriggersRealPageChangeWithoutWaitingForOldKey() {
        val tracker = AdjacentBoundaryTracker()
        assertTrue(tracker.onListRestart())
        assertNull(tracker.onAnchorSample("ch1_p1", 0, movedForward = true) { true })
        assertTrue(tracker.consumeInitialForward(nearForwardEdge = true))

        // 列表追加/重建后的首采样只建基线，不触发边界加载。
        assertFalse(tracker.onListRestart())
        assertNull(tracker.onAnchorSample("ch1_p1", 0, movedForward = true) { true })
        tracker.releaseBaseline()
        // 旧阅读键不再出现且用户已划走时，真实换页仍应立即触发，不永久等待旧键。
        assertEquals(true, tracker.onAnchorSample("ch2_p1", 1, movedForward = true) { true })
        assertNull(tracker.onAnchorSample("ch2_p1", 1, movedForward = true) { true })
    }

    @Test
    fun initialShortChapterPrefetchesOnceAfterRestoreAndListChangesNeverChain() {
        val tracker = AdjacentBoundaryTracker()
        assertTrue(tracker.onListRestart())
        tracker.holdBaseline()
        assertNull(tracker.onAnchorSample("ch1_p1", 0, movedForward = true) { true })
        assertTrue(tracker.hasPendingInitialForward)
        tracker.releaseBaseline()
        // 恢复完成后首次短章允许向前预取一次。
        assertTrue(tracker.consumeInitialForward(nearForwardEdge = true))
        assertFalse(tracker.consumeInitialForward(nearForwardEdge = true))

        // 追加、前插或失败重建后的列表重启不再触发首次预取，校正帧也只更新基线。
        assertFalse(tracker.onListRestart())
        assertNull(tracker.onAnchorSample("ch1_p1", 0, movedForward = true) { true })
        assertNull(tracker.onAnchorSample("ch2_p1", 1, movedForward = true) { true })
        assertFalse(tracker.consumeInitialForward(nearForwardEdge = true))
        tracker.releaseBaseline()
        assertEquals(true, tracker.onAnchorSample("ch2_p2", 2, movedForward = true) { true })

        assertFalse(tracker.onListRestart())
        assertNull(tracker.onAnchorSample("ch0_p2", 1, movedForward = false) { true })
        tracker.releaseBaseline()
        assertEquals(false, tracker.onAnchorSample("ch0_p1", 0, movedForward = false) { true })
    }

    @Test
    fun prefetchUrlsStillDeduplicateAndCapLimit() {
        val urls =
            collectComicPrefetchUrls(
                candidates = listOf(0, 1, 2),
                limit = 2,
                rawUrlsAt = { idx ->
                    when (idx) {
                        0 -> listOf("https://example.test/a.jpg", "https://example.test/a.jpg")
                        1 -> listOf("/offline/b.jpg", "https://example.test/b.jpg")
                        else -> listOf("https://example.test/c.jpg")
                    }
                },
                normalize = { it },
            )
        assertEquals(listOf("https://example.test/a.jpg", "https://example.test/b.jpg"), urls.toList())
    }

    @Test
    fun prefetchWindowReusesDedupAndLimitForDuplicateUrls() {
        val items =
            listOf(
                page(1, 1, "https://example.test/shared.jpg"),
                page(1, 2, "https://example.test/shared.jpg"),
                page(1, 3, "https://example.test/next.jpg"),
            )
        val plan = ComicPrefetchPlan(isForward = true, ahead = 3, behind = 0)
        val urls = collectComicPrefetchWindowUrls(items, currentIndex = 0, plan = plan, limit = 2) { it }
        assertEquals(
            listOf("https://example.test/shared.jpg", "https://example.test/next.jpg"),
            urls.toList(),
        )
    }
}
