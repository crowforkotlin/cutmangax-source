package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailViewportPolicyTest {
    @Test
    fun pinnedHeaders_skipCoveredRowsAndAlignVisibleContent() {
        assertFalse(detailChapterVisible(offset = 20, size = 60, obstruction = 80))
        assertTrue(detailChapterVisible(offset = 60, size = 60, obstruction = 80))
        assertEquals(-100, detailViewportScrollOffset(offset = 60, oldObstruction = 80, newObstruction = 100))
        assertEquals(-120, detailViewportScrollOffset(offset = 100, oldObstruction = 80, newObstruction = 100))
    }

    @Test
    fun wideAtTop_preservesCoverWhenNarrowing() {
        assertEquals(
            0,
            detailViewportTarget(
                wasNarrow = false,
                narrow = true,
                firstVisibleIndex = 0,
                firstVisibleOffset = 0,
                chapterIndex = 0,
                chapterCount = 20,
                columns = 2,
                hasError = true,
            ),
        )
    }

    @Test
    fun scrolledChapter_mapsToNewColumnsAndRetrySlot() {
        assertEquals(
            8,
            detailViewportTarget(
                wasNarrow = false,
                narrow = true,
                firstVisibleIndex = 3,
                firstVisibleOffset = 12,
                chapterIndex = 6,
                chapterCount = 20,
                columns = 2,
                hasError = true,
            ),
        )
        assertEquals(
            7,
            detailViewportTarget(
                wasNarrow = false,
                narrow = true,
                firstVisibleIndex = 3,
                firstVisibleOffset = 12,
                chapterIndex = 6,
                chapterCount = 20,
                columns = 2,
                hasError = false,
            ),
        )
        assertEquals(
            1,
            detailViewportTarget(
                wasNarrow = true,
                narrow = false,
                firstVisibleIndex = 7,
                firstVisibleOffset = 12,
                chapterIndex = 6,
                chapterCount = 20,
                columns = 4,
                hasError = false,
            ),
        )
    }

    @Test
    fun headerCount_includesRetryWithoutMovingChapterOrigin() {
        assertEquals(0, detailChapterHeaderCount(narrow = false, hasError = false))
        assertEquals(1, detailChapterHeaderCount(narrow = false, hasError = true))
        assertEquals(4, detailChapterHeaderCount(narrow = true, hasError = false))
        assertEquals(5, detailChapterHeaderCount(narrow = true, hasError = true))
    }

    @Test
    fun chapterRow_mapsFirstChapterAcrossColumnChanges() {
        assertEquals(2, detailGridAnchorTargetRow(row = 1, count = 10, oldColumns = 4, newColumns = 2))
        assertEquals(1, detailGridAnchorTargetRow(row = 2, count = 10, oldColumns = 2, newColumns = 4))
    }
}
