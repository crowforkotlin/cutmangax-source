package com.crow.module_book.reader.chrome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderSeekPreviewTest {
    @Test
    fun previewTargetClampsToWholePageAndRange() {
        assertEquals(3, previewTargetPage(3.9f, 10))
        assertEquals(1, previewTargetPage(0f, 10))
        assertEquals(10, previewTargetPage(99f, 10))
        assertNull(previewTargetPage(2f, 1))
        assertNull(previewTargetPage(2f, 0))
        assertNull(previewTargetPage(Float.NaN, 10))
    }

    @Test
    fun dragOnlyUpdatesLocalTargetAndFinishSeeksOnce() {
        val state = ReaderSeekPreviewState(10)
        assertEquals(3, state.onValueChange(3.7f))
        assertEquals(3.7f, state.dragValue)
        assertEquals(3, state.targetPage)
        assertEquals(3, state.takeSeekPage(currentPage = 1))
        assertNull(state.dragValue)
        assertNull(state.targetPage)
        assertNull(state.takeSeekPage(currentPage = 1))
    }

    @Test
    fun fastTapWithoutRecompositionKeepsLatestTarget() {
        val state = ReaderSeekPreviewState(10)
        state.onValueChange(2.1f)
        state.onValueChange(7.8f)
        assertEquals(7, state.takeSeekPage(currentPage = 2))
        assertNull(state.targetPage)
    }

    @Test
    fun finishSkipsSamePageInvalidTargetAndSinglePage() {
        val state = ReaderSeekPreviewState(5)
        state.onValueChange(2.9f)
        assertNull(state.takeSeekPage(currentPage = 2))
        assertNull(state.targetPage)

        state.onValueChange(4.2f)
        assertNull(resolveSeekPage(state.targetPage, currentPage = 4, totalPages = 5))
        assertEquals(4, state.takeSeekPage(currentPage = 1))

        assertNull(resolveSeekPage(1, currentPage = 1, totalPages = 1))
        assertNull(resolveSeekPage(0, currentPage = 1, totalPages = 5))
        assertNull(resolveSeekPage(6, currentPage = 1, totalPages = 5))

        val single = ReaderSeekPreviewState(1)
        assertNull(single.onValueChange(0f))
        assertNull(single.targetPage)
        assertNull(single.takeSeekPage(currentPage = 1))
    }

    @Test
    fun thumbnailAcceptsTheCurrentPageButNeverOverridesASliderDrag() {
        val state = ReaderSeekPreviewState(16)
        assertEquals(2, state.thumbnailTarget(2))
        assertNull(state.thumbnailTarget(0))
        assertNull(state.thumbnailTarget(17))
        state.onValueChange(14f)
        assertNull(state.thumbnailTarget(2))
        assertEquals(14, state.takeSeekPage(currentPage = 2))
        assertEquals(2, state.thumbnailTarget(2))
        assertEquals(1, ReaderSeekPreviewState(1).thumbnailTarget(1))
    }

    @Test
    fun cancelClearsPreviewWithoutSeeking() {
        val state = ReaderSeekPreviewState(10)
        state.onValueChange(6.4f)
        state.cancel()
        assertNull(state.dragValue)
        assertNull(state.targetPage)
        assertNull(state.takeSeekPage(currentPage = 1))
    }
}
