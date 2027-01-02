package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailChapterSlideTest {
    private val first = DetailChapterPageKey("main", 0, 0)
    private val second = DetailChapterPageKey("main", 0, 1)
    private val otherGroup = DetailChapterPageKey("extra", 1, 0)

    @Test
    fun directionUsesDisplayedGroupAndPage() {
        assertEquals(1, detailPageDirection(first, second))
        assertEquals(-1, detailPageDirection(second, first))
        assertEquals(1, detailPageDirection(second, otherGroup))
        assertEquals(-1, detailPageDirection(otherGroup, second))
        assertEquals(0, detailPageDirection(first, first))
    }

    @Test
    fun onlySuccessfulRequestedChangesAdvanceTheRevision() {
        assertEquals(8, detailPageRevisionAfterCommit(7, first, second, success = true, requested = true))
        assertEquals(7, detailPageRevisionAfterCommit(7, first, second, success = false, requested = true))
        assertEquals(7, detailPageRevisionAfterCommit(7, first, second, success = true, requested = false))
        assertEquals(7, detailPageRevisionAfterCommit(7, null, first, success = true, requested = true))
        assertEquals(7, detailPageRevisionAfterCommit(7, first, first, success = true, requested = true))
    }

    @Test
    fun reverseContinuesFromTheVisiblePositions() {
        val forward = nextDetailSlideTransition(emptyMap(), first, second)
        val visible = forward.start.keys.associateWith { forward.offset(it, 0.2f) }
        assertEquals(-0.2f, visible.getValue(first), 0.01f)
        assertEquals(0.8f, visible.getValue(second), 0.01f)
        val reverse = nextDetailSlideTransition(visible, second, first)
        assertEquals(visible.getValue(first), reverse.offset(first, 0f), 0.01f)
        assertEquals(visible.getValue(second), reverse.offset(second, 0f), 0.01f)
        assertEquals(0f, reverse.offset(first, 1f), 0.01f)
        assertEquals(1f, reverse.offset(second, 1f), 0.01f)
        assertEquals(52, detailSlideDuration(visible.getValue(first)))
    }

    @Test
    fun rapidForwardAndNonAdjacentChangesKeepVisiblePagesAdjacent() {
        val forward = nextDetailSlideTransition(emptyMap(), first, second)
        val visible = forward.start.keys.associateWith { forward.offset(it, 0.2f) }
        val next = nextDetailSlideTransition(visible, second, otherGroup)
        assertEquals(visible.getValue(first), next.offset(first, 0f), 0.01f)
        assertEquals(visible.getValue(second), next.offset(second, 0f), 0.01f)
        assertEquals(1f, next.offset(otherGroup, 0f) - next.offset(second, 0f), 0.01f)
        assertEquals(0f, next.offset(otherGroup, 1f), 0.01f)
        assertEquals(360, detailSlideDuration(1.8f))
    }

    @Test
    fun repeatedFastChangesKeepOnlyAdjacentVisiblePages() {
        val pages = (0..5).map { DetailChapterPageKey("main", 0, it) }
        val selections = pages + pages.asReversed().drop(1) + pages.drop(1)
        var selected = selections.first()
        var offsets = mapOf(selected to 0f)
        for (next in selections.drop(1)) {
            val visible = offsets.filterValues { kotlin.math.abs(it) < 0.9999f }
            val transition = nextDetailSlideTransition(offsets, selected, next)
            for ((page, position) in visible) {
                assertEquals(position, transition.offset(page, 0f), 0.0001f)
            }
            val starts = transition.start.values.sorted()
            for ((left, right) in starts.zipWithNext()) assertEquals(1f, right - left, 0.0001f)
            assertTrue(kotlin.math.abs(transition.start.getValue(next)) <= 2f)
            assertEquals(0f, transition.offset(next, 1f), 0.0001f)
            offsets = transition.start.keys.associateWith { transition.offset(it, 0.05f) }
            selected = next
        }
        val fallback = nextDetailSlideTransition(mapOf(selected to 2f), selected, pages.first())
        assertEquals(0f, fallback.offset(selected, 0f), 0.0001f)
    }

    @Test
    fun longAndShortPagesKeepVisibleOutgoingRowsUntilCompletion() {
        assertEquals(100, detailSlideRowCount(12, 100, true))
        assertEquals(12, detailSlideRowCount(12, 100, false))
        assertEquals(100, detailSlideRowCount(100, 12, true))
        assertEquals(0, detailSlideRowCount(0, 100, false))
        assertEquals(4, detailSlideRowCount(detailGridRowCount(12, 3), detailGridRowCount(6, 3), true))
    }
}
