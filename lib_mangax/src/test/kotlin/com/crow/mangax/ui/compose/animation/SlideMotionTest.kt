package com.crow.mangax.ui.compose.animation

import org.junit.Assert.assertEquals
import org.junit.Test

class SlideMotionTest {
    @Test
    fun sharedMotionConstantsStayUnified() {
        assertEquals(260, PAGE_ENTER_DURATION)
        assertEquals(200, PAGE_EXIT_DURATION)
        assertEquals(6, PAGE_SLIDE_FRACTION)
    }

    @Test
    fun indexDirectionTreatsIncreasingIndexAsForward() {
        assertEquals(SlideDirection.FORWARD, slideDirection(0, 1))
        assertEquals(SlideDirection.FORWARD, slideDirection(1, 3))
        assertEquals(SlideDirection.BACKWARD, slideDirection(2, 1))
        assertEquals(SlideDirection.BACKWARD, slideDirection(3, 1))
    }

    @Test
    fun booleanDirectionMapsForwardAndBackward() {
        assertEquals(SlideDirection.FORWARD, slideDirection(forward = true))
        assertEquals(SlideDirection.BACKWARD, slideDirection(forward = false))
    }

    @Test
    fun ltrForwardEntersFromRightAndExitsToLeft() {
        assertEquals(1, slideOffsetSign(SlideDirection.FORWARD, rtl = false, entering = true))
        assertEquals(-1, slideOffsetSign(SlideDirection.FORWARD, rtl = false, entering = false))
        assertEquals(100, slideOffsetPx(600, SlideDirection.FORWARD, rtl = false, entering = true))
        assertEquals(-100, slideOffsetPx(600, SlideDirection.FORWARD, rtl = false, entering = false))
    }

    @Test
    fun ltrBackwardEntersFromLeftAndExitsToRight() {
        assertEquals(-1, slideOffsetSign(SlideDirection.BACKWARD, rtl = false, entering = true))
        assertEquals(1, slideOffsetSign(SlideDirection.BACKWARD, rtl = false, entering = false))
        assertEquals(-100, slideOffsetPx(600, SlideDirection.BACKWARD, rtl = false, entering = true))
        assertEquals(100, slideOffsetPx(600, SlideDirection.BACKWARD, rtl = false, entering = false))
    }

    @Test
    fun rtlForwardEntersFromLeftAndExitsToRight() {
        assertEquals(-1, slideOffsetSign(SlideDirection.FORWARD, rtl = true, entering = true))
        assertEquals(1, slideOffsetSign(SlideDirection.FORWARD, rtl = true, entering = false))
        assertEquals(-100, slideOffsetPx(600, SlideDirection.FORWARD, rtl = true, entering = true))
        assertEquals(100, slideOffsetPx(600, SlideDirection.FORWARD, rtl = true, entering = false))
    }

    @Test
    fun rtlBackwardEntersFromRightAndExitsToLeft() {
        assertEquals(1, slideOffsetSign(SlideDirection.BACKWARD, rtl = true, entering = true))
        assertEquals(-1, slideOffsetSign(SlideDirection.BACKWARD, rtl = true, entering = false))
        assertEquals(100, slideOffsetPx(600, SlideDirection.BACKWARD, rtl = true, entering = true))
        assertEquals(-100, slideOffsetPx(600, SlideDirection.BACKWARD, rtl = true, entering = false))
    }

    @Test
    fun rtlMirrorsLtrExactlyOnce() {
        for (direction in SlideDirection.entries) {
            for (entering in listOf(true, false)) {
                val ltrSign = slideOffsetSign(direction, rtl = false, entering = entering)
                val rtlSign = slideOffsetSign(direction, rtl = true, entering = entering)
                assertEquals(-ltrSign, rtlSign)

                val ltrOffset = slideOffsetPx(600, direction, rtl = false, entering = entering)
                val rtlOffset = slideOffsetPx(600, direction, rtl = true, entering = entering)
                assertEquals(-ltrOffset, rtlOffset)
            }
        }
    }

    @Test
    fun integerOffsetUsesSharedFraction() {
        assertEquals(100, slideOffsetPx(600, SlideDirection.FORWARD, rtl = false, entering = true))
        assertEquals(99, slideOffsetPx(599, SlideDirection.FORWARD, rtl = false, entering = true))
        // LTR BACKWARD 进入沿用左侧进入约定：1200px 按共享比例取负，期望为 -200。
        assertEquals(-200, slideOffsetPx(1200, SlideDirection.BACKWARD, rtl = false, entering = true))
    }

    @Test
    fun floatOffsetUsesSharedFractionAndSign() {
        assertEquals(100f, slideOffsetPx(600f, SlideDirection.FORWARD, rtl = false, entering = true), 0f)
        assertEquals(-100f, slideOffsetPx(600f, SlideDirection.FORWARD, rtl = false, entering = false), 0f)
        assertEquals(40f, slideOffsetPx(240f, SlideDirection.BACKWARD, rtl = true, entering = true), 0f)
        assertEquals(-40f, slideOffsetPx(240f, SlideDirection.BACKWARD, rtl = true, entering = false), 0f)
    }
}
