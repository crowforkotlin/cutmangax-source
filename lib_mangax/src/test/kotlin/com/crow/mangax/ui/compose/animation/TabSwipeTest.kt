package com.crow.mangax.ui.compose.animation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabSwipeTest {
    @Test
    fun edgeOutwardPassesToParent() {
        // 首项向右外侧滑、末项向左外侧滑均不处理，留给外层
        assertNull(tabSwipeTarget(selectedIndex = 0, tabCount = 2, deltaX = 60f, rtl = false))
        assertNull(tabSwipeTarget(selectedIndex = 1, tabCount = 2, deltaX = -60f, rtl = false))
        assertEquals(0, tabSwipeTarget(1, 3, 60f, rtl = false) ?: -1)
        assertEquals(2, tabSwipeTarget(1, 3, -60f, rtl = false) ?: -1)
    }

    @Test
    fun nestedInnerEdgeLetsOuterSwitch() {
        // 内层首项向外滑不消费，外层仍可从中间标签切到前一个一级页
        assertNull(tabSwipeTarget(0, 2, 60f, rtl = false))
        assertEquals(0, tabSwipeTarget(1, 3, 60f, rtl = false) ?: -1)
        // 内层末项向外滑不消费，外层仍可从中间标签切到后一个一级页
        assertNull(tabSwipeTarget(1, 2, -60f, rtl = false))
        assertEquals(2, tabSwipeTarget(1, 3, -60f, rtl = false) ?: -1)
    }

    @Test
    fun adjacentTargetNeverLoops() {
        for (selected in 0 until 3) {
            for (dx in listOf(-100f, -1f, 1f, 100f)) {
                val target = tabSwipeTarget(selected, 3, dx, rtl = false) ?: continue
                assertEquals(1, kotlin.math.abs(target - selected))
                assertTrue(target in 0 until 3)
            }
        }
    }

    @Test
    fun rtlMirrorsSwipeDirection() {
        // RTL 下向右滑前进、向左滑后退，与 LTR 相反
        assertEquals(1, tabSwipeTarget(0, 3, 60f, rtl = true) ?: -1)
        assertEquals(0, tabSwipeTarget(1, 3, -60f, rtl = true) ?: -1)
        assertEquals(1, tabSwipeTarget(0, 3, -60f, rtl = false) ?: -1)
        assertEquals(0, tabSwipeTarget(1, 3, 60f, rtl = false) ?: -1)
        assertEquals(60f, tabSwipeProgressPx(0, 1, 60f, rtl = true))
        assertEquals(-60f, tabSwipeProgressPx(0, 1, -60f, rtl = true))
        assertEquals(60f, tabSwipeProgressPx(0, 1, -60f, rtl = false))
        assertEquals(-60f, tabSwipeProgressPx(0, 1, 60f, rtl = false))
    }

    @Test
    fun dynamicTabCountFollowsAnimePane() {
        // 未挂载番剧时两项，末项继续前进应放行；挂载后同一手势可切到第三项
        assertNull(tabSwipeTarget(1, 2, -60f, rtl = false))
        assertEquals(2, tabSwipeTarget(1, 3, -60f, rtl = false) ?: -1)
        assertEquals(1, tabSwipeTarget(2, 3, 60f, rtl = false) ?: -1)
        assertNull(tabSwipeTarget(0, 1, -60f, rtl = false))
        assertNull(tabSwipeTarget(2, 2, -60f, rtl = false))
        assertNull(tabSwipeTarget(-1, 3, -60f, rtl = false))
        assertNull(tabSwipeTarget(3, 3, -60f, rtl = false))
        // 手势中标签数量缩减后旧目标必须失效
        assertFalse(isValidTabTarget(selectedIndex = 1, tabCount = 2, targetIndex = 2))
        assertTrue(isValidTabTarget(selectedIndex = 1, tabCount = 3, targetIndex = 2))
    }

    @Test
    fun slopThenAxisLock() {
        assertEquals(TabSwipeAxis.None, tabSwipeAxis(4f, 3f, touchSlop = 8f))
        assertEquals(TabSwipeAxis.Horizontal, tabSwipeAxis(9f, 2f, touchSlop = 8f))
        assertEquals(TabSwipeAxis.Horizontal, tabSwipeAxis(-9f, 2f, touchSlop = 8f))
        assertEquals(TabSwipeAxis.Vertical, tabSwipeAxis(3f, 12f, touchSlop = 8f))
        assertEquals(TabSwipeAxis.Vertical, tabSwipeAxis(8f, 8f, touchSlop = 8f))
    }

    @Test
    fun shortSlowSwipeDoesNotCommit() {
        val distance = TAB_SWIPE_DISTANCE_DP
        val velocity = TAB_SWIPE_VELOCITY_DP_PER_SECOND
        assertFalse(shouldCommitTabSwipe(30f, 100f, distance, velocity))
        assertFalse(shouldCommitTabSwipe(47.9f, 399f, distance, velocity))
        assertFalse(shouldCommitTabSwipe(0f, 800f, distance, velocity))
    }

    @Test
    fun distanceOrFastFlingCommits() {
        val distance = TAB_SWIPE_DISTANCE_DP
        val velocity = TAB_SWIPE_VELOCITY_DP_PER_SECOND
        assertTrue(shouldCommitTabSwipe(48f, 0f, distance, velocity))
        assertTrue(shouldCommitTabSwipe(12f, 400f, distance, velocity))
        assertTrue(shouldCommitTabSwipe(80f, -100f, distance, velocity))
    }

    @Test
    fun reverseDragCancels() {
        val distance = TAB_SWIPE_DISTANCE_DP
        val velocity = TAB_SWIPE_VELOCITY_DP_PER_SECOND
        // 反拖到起点另一侧，位移投影为负，即使松手速度很大也不切换
        val reversed = tabSwipeProgressPx(0, 1, 60f, rtl = false)
        assertEquals(-60f, reversed)
        assertFalse(shouldCommitTabSwipe(reversed, 800f, distance, velocity))
        // 反拖回阈值内且速度不足
        val pulledBack = tabSwipeProgressPx(0, 1, -20f, rtl = false)
        assertEquals(20f, pulledBack)
        assertFalse(shouldCommitTabSwipe(pulledBack, 100f, distance, velocity))
        // 反向快速甩回也撤销
        assertFalse(shouldCommitTabSwipe(60f, -400f, distance, velocity))
    }
}
