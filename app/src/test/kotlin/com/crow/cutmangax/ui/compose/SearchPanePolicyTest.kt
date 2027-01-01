package com.crow.cutmangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPanePolicyTest {
    @Test
    fun splitRequiresWideLandscapeAndEnoughHeight() {
        assertFalse(supportsSearchDetailPane(999, 600))
        assertFalse(supportsSearchDetailPane(1200, 479))
        assertFalse(supportsSearchDetailPane(1100, 1200))
        assertTrue(supportsSearchDetailPane(1000, 480))
        assertTrue(supportsSearchDetailPane(1046, 555))
        assertFalse(supportsSearchDetailPane(999, 555))
        assertFalse(supportsSearchDetailPane(1046, 479))
    }

    @Test
    fun listWidthLeavesSpaceForDetailAndGap() {
        assertEquals(380f, searchPaneListWidth(1000f), 0f)
        assertEquals(486.4f, searchPaneListWidth(1280f), 0.01f)
        assertEquals(520f, searchPaneListWidth(2000f), 0f)
        assertTrue(1000f - searchPaneListWidth(1000f) - SEARCH_PANE_GAP_DP >= 600f)
    }

    @Test
    fun openDetailSurvivesWindowResize() {
        assertEquals(SearchPanePresentation.Split, searchPanePresentation(true, true))
        assertEquals(SearchPanePresentation.Overlay, searchPanePresentation(false, true))
        assertEquals(SearchPanePresentation.Split, searchPanePresentation(true, true))
        assertEquals(SearchPanePresentation.Hidden, searchPanePresentation(false, false))
    }
}
