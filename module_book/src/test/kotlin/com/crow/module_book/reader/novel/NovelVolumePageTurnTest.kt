package com.crow.module_book.reader.novel

import com.crow.module_book.ui.helper.NovelProgressStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelVolumePageTurnTest {
    private fun pages(count: Int): List<NovelPage> =
        List(count) { index ->
            NovelPage(columns = emptyList(), start = NovelPageStart(0, index))
        }

    private fun requestAt(
        chapter: Int,
        chapterCount: Int,
        page: Int,
        direction: Int,
    ): NovelTurnDecision {
        val neighbors = novelPagingNeighbors(chapter, chapterCount)
        val window = buildNovelPagingWindow(chapter, pages(2), emptyList(), emptyList())
        return NovelPagingTurnPlanner.request(
            window,
            NovelPageKey(chapter, page),
            null,
            0,
            direction,
            neighbors.hasPrevChapter,
            neighbors.hasNextChapter,
        )
    }

    @Test
    fun firstPageHandsBackwardTurnToPreviousVolumeAndResolvesItsLastChapter() {
        val decision = requestAt(0, 3, 0, -1)
        assertEquals(-1, decision.chapterDelta)
        assertEquals(0, decision.overflow)
        val jump = novelVolumePageTurnJump("previous", decision.chapterDelta)
        assertEquals(NovelVolumePageEdge.END, jump?.pageEdge)
        val progress = resolveNovelVolumePageTurnProgress(jump, "previous", 4, NovelProgressStore.MODE_PAGED)
        assertEquals(3, progress?.chapterIndex)
        assertEquals(NovelProgressStore.AT_END, progress?.index)
        assertEquals(NovelProgressStore.MODE_PAGED, progress?.mode)
        val restore = NovelRestore(chapterIndex = 3, atEnd = checkNotNull(progress).isAtEnd)
        assertEquals(6, NovelRestoreResolver.resolvePagedPage(pages(7), restore, chapterIndex = 3, initialPage = 0))
    }

    @Test
    fun lastPageHandsForwardTurnToNextVolumeAndResolvesItsFirstChapter() {
        val decision = requestAt(2, 3, 1, 1)
        assertEquals(1, decision.chapterDelta)
        assertEquals(0, decision.overflow)
        val jump = novelVolumePageTurnJump("next", decision.chapterDelta)
        assertEquals(NovelVolumePageEdge.START, jump?.pageEdge)
        val progress = resolveNovelVolumePageTurnProgress(jump, "next", 5, NovelProgressStore.MODE_PAGED)
        assertEquals(0, progress?.chapterIndex)
        assertEquals(NovelLocation(0, 0, 0), progress?.location)
    }

    @Test
    fun missingPaginationWithinVolumeWaitsAndResumesInBothDirections() {
        val neighbors = novelPagingNeighbors(1, 3)
        assertTrue(neighbors.hasPrevChapter)
        assertTrue(neighbors.hasNextChapter)
        val waitingWindow = buildNovelPagingWindow(1, pages(2), emptyList(), emptyList())
        val readyWindow = buildNovelPagingWindow(1, pages(2), pages(3), pages(4))
        for (direction in listOf(-1, 1)) {
            val settled = NovelPageKey(1, if (direction < 0) 0 else 1)
            val waiting = NovelPagingTurnPlanner.request(waitingWindow, settled, null, 0, direction, true, true)
            assertEquals(direction, waiting.overflow)
            assertEquals(0, waiting.chapterDelta)
            val resumed = NovelPagingTurnPlanner.resume(readyWindow, settled, waiting.overflow, true, true)
            assertEquals(NovelPageKey(if (direction < 0) 0 else 2, if (direction < 0) 2 else 0), resumed.target)
            assertEquals(0, resumed.overflow)
        }
    }

    @Test
    fun singleChapterHasNoLocalNeighborsAndBothEdgesLeaveTheVolume() {
        val neighbors = novelPagingNeighbors(0, 1)
        assertFalse(neighbors.hasPrevChapter)
        assertFalse(neighbors.hasNextChapter)
        assertEquals(-1, requestAt(0, 1, 0, -1).chapterDelta)
        assertEquals(1, requestAt(0, 1, 1, 1).chapterDelta)
    }

    @Test
    fun rapidTurnsAcrossTheLastChapterWaitForRecenteringThenLeaveTheVolumeOnce() {
        val before = buildNovelPagingWindow(0, pages(1), emptyList(), pages(1))
        val first = NovelTurnContext(before, NovelPageKey(0, 0), hasPrevChapter = false, hasNextChapter = true)
        val queued = NovelTurnProgress().queue(1).queue(1).drain(first)
        assertEquals(NovelPageKey(1, 0), queued.progress.target)
        assertEquals(1, queued.progress.overflow)
        assertEquals(0, queued.chapterDelta)
        val after = buildNovelPagingWindow(1, pages(1), pages(1), emptyList())
        val last = NovelTurnContext(after, NovelPageKey(1, 0), hasPrevChapter = true, hasNextChapter = false)
        val resumed = queued.progress.arrived(last.settled).resume(last)
        assertEquals(1, resumed.chapterDelta)
        assertEquals(NovelTurnProgress(), resumed.progress)
        assertEquals(0, resumed.progress.resume(last).chapterDelta)
    }

    @Test
    fun quickTurnWaitsForTheEdgePageAndCanBeUndoneBeforeTheVolumeChanges() {
        val window = buildNovelPagingWindow(0, pages(2), emptyList(), emptyList())
        for (direction in listOf(-1, 1)) {
            val start = NovelPageKey(0, if (direction == 1) 0 else 1)
            val edge = NovelPageKey(0, 1 - start.pageIndex)
            val context =
                NovelTurnContext(
                    window,
                    start,
                    hasPrevChapter = false,
                    hasNextChapter = false,
                    hasPrevVolume = direction == -1,
                    hasNextVolume = direction == 1,
                )
            val bookEdge = context.copy(hasPrevVolume = false, hasNextVolume = false)
            val atEnd = NovelTurnProgress().queue(direction).queue(direction).drain(bookEdge)
            assertEquals(direction, atEnd.chapterDelta)
            assertEquals(0, atEnd.progress.overflow)
            val waiting = NovelTurnProgress().queue(direction).queue(direction).drain(context)
            assertEquals(0, waiting.chapterDelta)
            assertEquals(edge, waiting.progress.target)
            assertEquals(direction, waiting.progress.overflow)
            val cancelled = waiting.progress.request(context, -direction)
            assertEquals(0, cancelled.chapterDelta)
            assertEquals(0, cancelled.progress.overflow)
            val arrived = waiting.progress.arrived(edge).resume(context.copy(settled = edge))
            assertEquals(direction, arrived.chapterDelta)
            assertEquals(NovelTurnProgress(), arrived.progress)
        }
    }

    @Test
    fun oppositeTurnCancelsOnlyAPendingPageSwitch() {
        for (direction in listOf(-1, 1)) {
            val jump = novelVolumePageTurnJump("target", direction)
            assertTrue(reversesNovelVolumeTurn(jump, -direction))
            assertFalse(reversesNovelVolumeTurn(jump, direction))
            assertFalse(reversesNovelVolumeTurn(null, -direction))
            assertFalse(reversesNovelVolumeTurn(NovelVolumeJump("target"), -direction))
        }
    }

    @Test
    fun replacedOrInvalidRequestsCannotApplyAnOldVolumeEdge() {
        val backward = novelVolumePageTurnJump("v1", -1)
        val forward = novelVolumePageTurnJump("v3", 1)
        assertNull(resolveNovelVolumePageTurnProgress(backward, "v3", 3, NovelProgressStore.MODE_PAGED))
        assertNull(resolveNovelVolumePageTurnProgress(forward, "v1", 3, NovelProgressStore.MODE_PAGED))
        assertNull(resolveNovelVolumePageTurnProgress(backward, "v1", 0, NovelProgressStore.MODE_PAGED))
        assertNull(novelVolumePageTurnJump("v1", 0))
        val source = NovelReturnSource("v0", NovelProgressStore.Progress(0, 0, 0, NovelProgressStore.MODE_PAGED))
        assertEquals(source, resolveNovelReturnSourceAfterRender(source, backward, "v1"))
        assertEquals(source, resolveNovelReturnSourceAfterRender(source, forward, "v3"))
    }
}
