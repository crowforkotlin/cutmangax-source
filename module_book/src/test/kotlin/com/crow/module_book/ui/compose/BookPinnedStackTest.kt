package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPinnedStackTest {
    @Test
    fun stackRequiresRoomForContent() {
        assertTrue(canPinDetailStack(200, 56, 48, 96))
        assertFalse(canPinDetailStack(199, 56, 48, 96))
        assertFalse(canPinDetailStack(200, 0, 48, 96))
    }

    @Test
    fun layersPinAndReleaseInReverseOrder() {
        assertEquals(136, detailTabsTop(80, 56, 120, true))
        assertEquals(80, detailButtonsTop(80, true))
        assertEquals(0, detailButtonsTop(-10, true))
        assertEquals(-10, detailButtonsTop(-10, false))
        assertEquals(90, detailTabsTop(-10, 56, 90, true))
        assertEquals(56, detailTabsTop(-10, 56, 40, true))
        assertEquals(56, detailTabsTop(-56, 56, -48, true))
        assertEquals(75, detailTabsTop(19, 56, 75, true))
        assertEquals(40, detailTabsTop(-10, 56, 40, false))
        assertEquals(-48, detailSlotTop(null, 4, 3, 48, 300))
        assertEquals(301, detailSlotTop(null, 0, 3, 48, 300))
        assertEquals(27, detailSlotTop(27, 3, 3, 64, 300))
    }

    @Test
    fun gridSwitchKeepsVisibleHeadersInPlace() {
        assertFalse(detailCanAnchorGrid(false, 3, 20, 56))
        assertTrue(detailCanAnchorGrid(false, 4, null, 56))
        assertFalse(detailCanAnchorGrid(true, 2, 80, 56))
        assertTrue(detailCanAnchorGrid(true, 3, 56, 56))
        assertTrue(detailCanAnchorGrid(true, 4, null, 56))
    }
}
