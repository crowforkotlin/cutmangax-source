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
    fun directionBoundariesCoverFirstLastAndAdjacentTabs() {
        assertEquals(1, tabSlideDirection(0, 1))
        assertEquals(1, tabSlideDirection(1, 2))
        assertEquals(-1, tabSlideDirection(1, 0))
        assertEquals(-1, tabSlideDirection(2, 1))
        assertEquals(0, tabSlideDirection(0, 0))
        assertEquals(0, tabSlideDirection(2, 2))
    }

    @Test
    fun translationUsesActualWidthAndMirrorsInRtl() {
        assertEquals(120f, tabSlideTranslationX(0.5f, 240f, isRtl = false), 0f)
        assertEquals(-120f, tabSlideTranslationX(0.5f, 240f, isRtl = true), 0f)
    }

    @Test
    fun axisSelectsMeasuredDimensionAndClearsInactiveComponent() {
        val width = 360f
        val height = 640f
        // 默认水平轴按宽度换算，纵向分量清零
        assertEquals(90f, tabSlideTranslationX(0.25f, width, isRtl = false), 0f)
        assertEquals(-90f, tabSlideTranslationX(0.25f, width, isRtl = true), 0f)
        assertEquals(0f, tabSlideTranslationY(0.25f, height), 0f)
        // 纵向轴按容器实测高度换算，RTL 下也不镜像，横向分量清零
        assertEquals(160f, tabSlideTranslationY(0.25f, height, axis = TabSlideAxis.VERTICAL), 0f)
        assertEquals(-320f, tabSlideTranslationY(-0.5f, height, axis = TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationX(0.25f, width, isRtl = false, axis = TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationX(-0.5f, width, isRtl = true, axis = TabSlideAxis.VERTICAL), 0f)
    }

    @Test
    fun axisSwitchLeavesNoOffsetOnInactiveComponentForBoundaryOffsets() {
        val offsets = listOf(-2f, -1.5f, -0.5f, 0f, 0.5f, 1.5f, 2f)
        offsets.forEach { offset ->
            assertEquals(0f, tabSlideTranslationX(offset, 360f, isRtl = false, axis = TabSlideAxis.VERTICAL), 0f)
            assertEquals(0f, tabSlideTranslationX(offset, 360f, isRtl = true, axis = TabSlideAxis.VERTICAL), 0f)
            assertEquals(0f, tabSlideTranslationY(offset, 640f, axis = TabSlideAxis.HORIZONTAL), 0f)
        }
    }

    @Test
    fun verticalAdjacentSwitchFollowsRailOrderWithoutRtlMirror() {
        val height = 640f
        val toLower = nextTabSlideTransition(mapOf(0 to 0f), oldSelected = 0, newSelected = 1)
        // 下方目标从 +1 屏（底部）移到原点；当前页向 -1 屏（顶部）移出
        assertEquals(height, tabSlideTranslationY(toLower.startOffsets.getValue(1), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(toLower.targetOffsets.getValue(1), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(toLower.startOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(-height, tabSlideTranslationY(toLower.targetOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)

        val toUpper = nextTabSlideTransition(mapOf(1 to 0f), oldSelected = 1, newSelected = 0)
        // 上方目标从 -1 屏（顶部）移到原点；当前页向 +1 屏（底部）移出
        assertEquals(-height, tabSlideTranslationY(toUpper.startOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(toUpper.targetOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(toUpper.startOffsets.getValue(1), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(height, tabSlideTranslationY(toUpper.targetOffsets.getValue(1), height, TabSlideAxis.VERTICAL), 0f)
    }

    @Test
    fun verticalBoundaryJumpStaysOnePageAwayInLayoutDirection() {
        val height = 640f
        val toBottom = nextTabSlideTransition(mapOf(0 to 0f), oldSelected = 0, newSelected = 2)
        assertEquals(height, tabSlideTranslationY(toBottom.startOffsets.getValue(2), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(toBottom.targetOffsets.getValue(2), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(-height, tabSlideTranslationY(toBottom.targetOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)

        val toTop = nextTabSlideTransition(mapOf(2 to 0f), oldSelected = 2, newSelected = 0)
        assertEquals(-height, tabSlideTranslationY(toTop.startOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(toTop.targetOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(height, tabSlideTranslationY(toTop.targetOffsets.getValue(2), height, TabSlideAxis.VERTICAL), 0f)
    }

    @Test
    fun verticalRapidReversalContinuesFromCurrentOffsets() {
        val height = 640f
        val current = mapOf(0 to -0.4f, 1 to 0.6f)
        val transition = nextTabSlideTransition(current, oldSelected = 1, newSelected = 0)
        assertEquals(-0.4f * height, tabSlideTranslationY(transition.startOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0.6f * height, tabSlideTranslationY(transition.startOffsets.getValue(1), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(0f, tabSlideTranslationY(transition.targetOffsets.getValue(0), height, TabSlideAxis.VERTICAL), 0f)
        assertEquals(height, tabSlideTranslationY(transition.targetOffsets.getValue(1), height, TabSlideAxis.VERTICAL), 0f)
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

    @Test
    fun progressIsReadOnlyForMovingPages() {
        val transition = TabSlideTransition(mapOf(0 to 0f, 1 to 1f), mapOf(0 to 0f, 1 to 0f))
        var reads = 0

        fun progress(): Float {
            reads++
            return 0.25f
        }
        assertEquals(0f, transition.offsetAt(0, ::progress)!!, 0f)
        assertEquals(null, transition.offsetAt(2, ::progress))
        assertEquals(0, reads)
        assertEquals(0.75f, transition.offsetAt(1, ::progress)!!, 0f)
        assertEquals(1, reads)
    }

    @Test
    fun interruptedTransitionReadsProgressOnlyForVisibleMovingPages() {
        val transition = nextTabSlideTransition(mapOf(0 to -0.4f, 1 to 0.6f, 2 to 2f), 1, 0)
        var reads = 0

        fun progress(): Float {
            reads++
            return 0.5f
        }
        assertEquals(-0.2f, transition.offsetAt(0, ::progress)!!, 1e-5f)
        assertEquals(0.8f, transition.offsetAt(1, ::progress)!!, 1e-5f)
        assertEquals(null, transition.offsetAt(2, ::progress))
        assertEquals(2, reads)
    }
}
