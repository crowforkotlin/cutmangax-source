package com.crow.mangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkViewTest {
    @Test
    fun viewsRememberIndependently() {
        var mask = 0
        for (view in WorkView.entries) {
            assertTrue(workViewIsGrid(mask, view))
            mask = updateWorkListMask(mask, view, false)
            assertFalse(workViewIsGrid(mask, view))
        }
        for (view in WorkView.entries) {
            mask = updateWorkListMask(mask, view, true)
            assertTrue(workViewIsGrid(mask, view))
        }
        assertEquals(0, mask)
    }

    @Test
    fun unknownBitsAndResetUseSafeDefaults() {
        assertEquals(0, normalizeWorkListMask(-1))
        assertEquals(1, normalizeWorkListMask(0x101))
        assertTrue(WorkView.entries.all { workViewIsGrid(0, it) })
        val mask = updateWorkListMask(0, WorkView.Search, false)
        assertFalse(workViewIsGrid(mask, WorkView.Search))
        assertTrue(workViewIsGrid(mask, WorkView.Browse))
        assertEquals(mask, updateWorkListMask(mask, WorkView.Search, false))
    }
}
