package com.crow.mangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailHeaderLayoutTest {
    @Test
    fun metadataMovesBelowWhenWidthOrTextSizeRequiresIt() {
        assertFalse(detailHeaderLayout(180f, 1f).sideBySide)
        assertTrue(detailHeaderLayout(400f, 1f).sideBySide)
        assertFalse(detailHeaderLayout(400f, 2f).sideBySide)
        assertEquals(0f, detailHeaderLayout(0f, 1f).coverWidth, 0f)
        assertEquals(180f, detailHeaderLayout(1000f, 1f).coverWidth, 0f)
        val floating = detailHeaderLayout(1046f, 1.16f, 555f - 96f)
        assertTrue(floating.coverWidth * 4f / 3f <= (555f - 96f) * 0.4f + 0.01f)
        assertTrue(floating.sideBySide)
        assertEquals(60f, detailHeaderLayout(800f, 1f, 200f).coverWidth, 0.01f)
    }
}
