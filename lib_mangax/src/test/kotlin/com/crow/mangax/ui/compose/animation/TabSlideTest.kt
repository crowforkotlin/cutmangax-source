package com.crow.mangax.ui.compose.animation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabSlideTest {
    @Test
    fun directionFollowsIndexOrder() {
        assertEquals(1, tabSlideDirection(0, 2))
        assertEquals(-1, tabSlideDirection(2, 0))
        assertEquals(0, tabSlideDirection(1, 1))
    }

    @Test
    fun translationUsesActualWidthAndMirrorsInRtl() {
        assertEquals(120f, tabSlideTranslationX(0.5f, 240f, isRtl = false), 0f)
        assertEquals(-120f, tabSlideTranslationX(0.5f, 240f, isRtl = true), 0f)
    }

    @Test
    fun adjacentSwitchKeepsPagesOneWidthApart() {
        val transition = nextTabSlideTransition(mapOf(0 to 0f), oldSelected = 0, newSelected = 1)
        assertEquals(setOf(0, 1), transition.startOffsets.keys)
        assertEquals(0f, transition.startOffsets.getValue(0), 0f)
        assertEquals(1f, transition.startOffsets.getValue(1), 0f)
        assertEquals(-1f, transition.targetOffsets.getValue(0), 0f)
        assertEquals(0f, transition.targetOffsets.getValue(1), 0f)
        for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val gap = transition.offsetAt(1, progress)!! - transition.offsetAt(0, progress)!!
            assertEquals(1f, gap, 1e-5f)
        }
    }

    @Test
    fun nonAdjacentJumpSkipsIntermediatePage() {
        // 已访问但离屏的中间页（偏移 2）不应被拉入本次过渡
        val transition =
            nextTabSlideTransition(
                currentOffsets = mapOf(0 to 0f, 1 to 2f),
                oldSelected = 0,
                newSelected = 2,
            )
        assertEquals(setOf(0, 2), transition.startOffsets.keys)
        assertFalse(1 in transition.startOffsets)
        assertEquals(1f, transition.startOffsets.getValue(2), 0f)
        assertEquals(-1f, transition.targetOffsets.getValue(0), 0f)
        assertEquals(0f, transition.targetOffsets.getValue(2), 0f)
    }

    @Test
    fun reversalContinuesFromCurrentOffsets() {
        val current = mapOf(0 to -0.4f, 1 to 0.6f)
        val transition = nextTabSlideTransition(current, oldSelected = 1, newSelected = 0)
        assertEquals(-0.4f, transition.startOffsets.getValue(0), 1e-5f)
        assertEquals(0.6f, transition.startOffsets.getValue(1), 1e-5f)
        assertEquals(0f, transition.targetOffsets.getValue(0), 1e-5f)
        assertEquals(1f, transition.targetOffsets.getValue(1), 1e-5f)
        // 两页位移量一致，反向过程中仍保持整宽相邻
        val delta0 = transition.targetOffsets.getValue(0) - transition.startOffsets.getValue(0)
        val delta1 = transition.targetOffsets.getValue(1) - transition.startOffsets.getValue(1)
        assertEquals(delta0, delta1, 1e-5f)
        val gap = transition.offsetAt(1, 0.5f)!! - transition.offsetAt(0, 0.5f)!!
        assertEquals(1f, gap, 1e-5f)
    }

    @Test
    fun rapidSequentialSwitchExtendsStripWithoutGap() {
        val current = mapOf(0 to -0.4f, 1 to 0.6f)
        val transition = nextTabSlideTransition(current, oldSelected = 1, newSelected = 2)
        assertEquals(1.6f, transition.startOffsets.getValue(2), 1e-5f)
        assertEquals(-2f, transition.targetOffsets.getValue(0), 1e-5f)
        assertEquals(-1f, transition.targetOffsets.getValue(1), 1e-5f)
        assertEquals(0f, transition.targetOffsets.getValue(2), 1e-5f)
        val deltas =
            transition.startOffsets.keys.map { index ->
                transition.targetOffsets.getValue(index) - transition.startOffsets.getValue(index)
            }
        assertTrue(deltas.all { kotlin.math.abs(it - deltas.first()) < 1e-5f })
        for (progress in listOf(0f, 0.5f, 1f)) {
            val offsets = listOf(0, 1, 2).map { transition.offsetAt(it, progress)!! }
            assertEquals(1f, offsets[1] - offsets[0], 1e-5f)
            assertEquals(1f, offsets[2] - offsets[1], 1e-5f)
        }
    }

    @Test
    fun hiddenVisitedPageIsNotPulledAcrossScreen() {
        val current = mapOf(0 to 0f, 1 to -1.5f, 2 to 1.5f)
        val transition = nextTabSlideTransition(current, oldSelected = 0, newSelected = 2)
        assertEquals(setOf(0, 2), transition.startOffsets.keys)
        assertEquals(1f, transition.startOffsets.getValue(2), 1e-5f)
        assertEquals(-1f, transition.targetOffsets.getValue(0), 1e-5f)
    }

    @Test
    fun sameSelectionKeepsCurrentLayout() {
        val current = mapOf(0 to -0.25f, 1 to 0.75f)
        val transition = nextTabSlideTransition(current, oldSelected = 0, newSelected = 0)
        assertEquals(current, transition.startOffsets)
        assertEquals(current, transition.targetOffsets)
    }
}
