package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelPagingTurnProgressTest {
    private fun pages(count: Int): List<NovelPage> = List(count) { index -> NovelPage(emptyList(), NovelPageStart(0, index)) }

    private fun context(
        page: Int,
        previous: List<NovelPage> = pages(3),
        next: List<NovelPage> = pages(3),
    ): NovelTurnContext =
        NovelTurnContext(
            buildNovelPagingWindow(3, pages(4), previous, next),
            NovelPageKey(3, page),
            hasPrevChapter = true,
            hasNextChapter = true,
        )

    @Test
    fun reverseRequestsUsePendingTargetInsteadOfIntermediatePage() {
        val context = context(1)
        var progress = NovelTurnProgress()
        repeat(3) { progress = progress.request(context, 1).progress }
        assertEquals(NovelPageKey(4, 0), progress.target)
        progress = progress.request(context, -1).progress
        assertEquals(NovelPageKey(3, 3), progress.target)
        progress = progress.request(context, -1).progress
        assertEquals(NovelPageKey(3, 2), progress.target)
        assertEquals(progress, progress.arrived(NovelPageKey(3, 1)))
        assertNull(progress.arrived(NovelPageKey(3, 2)).target)
    }

    @Test
    fun queuedOppositesCancelAndDrainFromReboundPosition() {
        val queued = NovelTurnProgress().queue(1).queue(1).queue(-1)
        val rebound = context(2)
        val drained = queued.drain(rebound)
        assertEquals(NovelPageKey(3, 3), drained.progress.target)
        assertEquals(0, drained.progress.queued)
        assertEquals(NovelTurnProgress(), queued.queue(-1))
    }

    @Test
    fun missingNeighborWaitsThenResumesInBothDirections() {
        val forward = context(3, next = emptyList())
        val waiting = NovelTurnProgress().request(forward, 1).progress
        assertEquals(1, waiting.overflow)
        val ready = waiting.arrived(waiting.target).resume(context(3))
        assertEquals(NovelPageKey(4, 0), ready.progress.target)
        assertEquals(0, ready.progress.overflow)

        val backward = context(0, previous = emptyList())
        val back = NovelTurnProgress().request(backward, -1).progress
        assertEquals(-1, back.overflow)
        assertEquals(
            NovelPageKey(2, 2),
            back
                .arrived(back.target)
                .resume(context(0))
                .progress.target,
        )
    }

    @Test
    fun interruptedAnimationCannotClearNewTargetAndResetDropsOldWork() {
        val first = NovelPageKey(3, 2)
        val second = NovelPageKey(3, 3)
        val progress = NovelTurnProgress(second, overflow = 1, queued = -1)
        assertEquals(progress, progress.interrupted(first, false))
        assertEquals(progress, progress.interrupted(second, true))
        assertNull(progress.interrupted(second, false).target)
        val rebound = NovelTurnProgress()
        assertEquals(NovelPageKey(3, 1), rebound.request(context(0), 1).progress.target)
    }

    @Test
    fun dragOwnsInputThroughFlingUntilScrollingStops() {
        val turns = NovelPagingTurnState()
        turns.request(context(1), 1)
        turns.queue(1)
        turns.updateInput(dragged = true, scrolling = true, selection = false)
        assertTrue(turns.gestureActive)
        assertNull(turns.target)
        assertEquals(0, turns.queued)
        turns.updateInput(dragged = false, scrolling = true, selection = false)
        assertTrue(turns.gestureActive)
        turns.updateInput(dragged = false, scrolling = false, selection = false)
        assertFalse(turns.gestureActive)
    }

    @Test
    fun selectionAndRebindingClearPendingWorkWithoutLateCancellationClearingNewTarget() {
        val turns = NovelPagingTurnState()
        turns.request(context(1), 1)
        val oldTarget = requireNotNull(turns.target)
        turns.queue(-1)
        turns.updateInput(dragged = false, scrolling = false, selection = true)
        assertNull(turns.target)
        assertEquals(0, turns.queued)
        turns.request(context(2), -1)
        val newTarget = turns.target
        turns.interrupted(oldTarget, keepTarget = false)
        assertEquals(newTarget, turns.target)
        turns.clear()
        assertNull(turns.target)
        assertEquals(0, turns.overflow)
    }
}
