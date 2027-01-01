package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBannerPolicyTest {
    @Test
    fun homeBannerFitsAvailableWidthAndHeight() {
        val phone = homeBannerSize(360f, 800f, 2f, false)
        assertEquals(360f, phone.first, 0.01f)
        assertEquals(180f, phone.second, 0.01f)
        val landscape = homeBannerSize(500f, 300f, 2f, false)
        assertEquals(240f, landscape.first, 0.01f)
        assertEquals(120f, landscape.second, 0.01f)
        val tiny = homeBannerSize(80f, 50f, 2f, false)
        assertEquals(80f, tiny.first, 0.01f)
        assertEquals(40f, tiny.second, 0.01f)
        val wide = homeBannerSize(1200f, 800f, 2f, true)
        assertEquals(520f, wide.first, 0.01f)
        assertEquals(260f, wide.second, 0.01f)
    }

    @Test
    fun topicBannerHeightIsBounded() {
        assertEquals(90f, topicBannerHeight(300f, 2f, 90f), 0.01f)
        assertEquals(50f, topicBannerHeight(300f, 6f, 90f), 0.01f)
        assertEquals(90f, topicBannerHeight(300f, 0.5f, 90f), 0.01f)
        assertEquals(0f, topicBannerHeight(-10f, 2f, 90f), 0.01f)
        assertEquals(0f, topicBannerHeight(300f, 0f, 90f), 0.01f)
    }

    @Test
    fun autoScrollRequiresVisibleActivePageMultipleImagesAndNoInteraction() {
        assertTrue(shouldAutoScrollBanner(activeAndVisible = true, interacting = false, count = 2))
        assertFalse(shouldAutoScrollBanner(activeAndVisible = false, interacting = false, count = 2))
        assertFalse(shouldAutoScrollBanner(activeAndVisible = true, interacting = true, count = 2))
        assertFalse(shouldAutoScrollBanner(activeAndVisible = true, interacting = false, count = 1))
        assertFalse(shouldAutoScrollBanner(activeAndVisible = true, interacting = false, count = 0))
    }

    @Test
    fun virtualPagesWrapInBothDirections() {
        val start = Int.MAX_VALUE shr 1
        assertEquals(0, pageMapper(start, 3, start))
        assertEquals(2, pageMapper(start, 3, start - 1))
        assertEquals(0, pageMapper(start, 3, start + 3))
        assertEquals(2, pageMapper(start, 3, start + 5))
    }
}
