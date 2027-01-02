package com.crow.mangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailPaneLayoutTest {
    @Test
    fun panesRespectWindowAndTextScale() {
        assertFalse(resolveDetailPaneLayout(679f, 800f, 1f, false).wide)
        assertFalse(resolveDetailPaneLayout(900f, 239f, 1f, false).wide)
        assertFalse(resolveDetailPaneLayout(1200f, 800f, 1f, true).wide)
        assertFalse(resolveDetailPaneLayout(800f, 800f, 1.6f, false).wide)
        val regular = resolveDetailPaneLayout(680f, 300f, 1f, false)
        assertTrue(regular.wide)
        assertTrue(680f - regular.sidebarWidth - regular.gap >= 300f)
        val large = resolveDetailPaneLayout(1800f, 800f, 1f, false)
        assertEquals(420f, large.sidebarWidth, 0.01f)
    }

    @Test
    fun headerRespectsHeightAndKeepsTextReadable() {
        val short = detailHeaderLayout(500f, 1f, 200f)
        assertEquals(60f, short.coverWidth, 0.01f)
        assertTrue(short.sideBySide)
        assertFalse(detailHeaderLayout(180f, 1.5f, 400f).sideBySide)
        assertEquals(0f, detailHeaderLayout(400f, 1f, 0f).coverWidth, 0.01f)
    }
}
