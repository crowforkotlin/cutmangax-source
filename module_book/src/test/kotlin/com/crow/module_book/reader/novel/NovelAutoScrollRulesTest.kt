package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelAutoScrollRulesTest {
    @Test
    fun runGateIsClosedByDefaultAndNeedsExplicitRestart() {
        val gate = NovelAutoScrollRunGate()

        assertFalse(gate.isRunning())
        assertNull(gate.activeRun())

        val firstRun = gate.start()
        assertTrue(gate.isRunning())
        assertTrue(gate.isActive(firstRun))

        gate.stop()
        assertFalse(gate.isRunning())
        assertFalse(gate.isActive(firstRun))

        val resumedRun = gate.start()
        assertTrue(gate.isRunning())
        assertTrue(firstRun != resumedRun)
        assertFalse(gate.isActive(firstRun))
        assertTrue(gate.isActive(resumedRun))
    }

    @Test
    fun touchGateSuppressesOnlyTheStoppingTapAndResetsForManualTouch() {
        val gate = NovelAutoScrollTouchGate()

        gate.onBodyTouch(false)
        assertFalse(gate.consumeSuppressedTap())

        gate.onBodyTouch(true)
        assertTrue(gate.consumeSuppressedTap())
        assertFalse(gate.consumeSuppressedTap())

        // 停止手势若随后拖动，点击回调不会消费标记；下一次手动落指必须恢复原点击逻辑。
        gate.onBodyTouch(true)
        gate.onBodyTouch(false)
        assertFalse(gate.consumeSuppressedTap())
    }

    @Test
    fun speedPresetsIncreaseMonotonically() {
        assertTrue(NovelAutoScrollSpeed.SLOW.dpPerSecond < NovelAutoScrollSpeed.NORMAL.dpPerSecond)
        assertTrue(NovelAutoScrollSpeed.NORMAL.dpPerSecond < NovelAutoScrollSpeed.FAST.dpPerSecond)
    }

    @Test
    fun frameDeltaRejectsInvalidFramesAndClampsAbnormalGaps() {
        assertEquals(0L, novelAutoScrollFrameDeltaNanos(0L, 1_000_000_000L))
        assertEquals(0L, novelAutoScrollFrameDeltaNanos(2_000L, 2_000L))
        assertEquals(0L, novelAutoScrollFrameDeltaNanos(2_000L, 1_000L))
        assertEquals(
            16_666_667L,
            novelAutoScrollFrameDeltaNanos(1_000_000_000L, 1_016_666_667L),
        )
        assertEquals(
            NOVEL_AUTO_SCROLL_MAX_FRAME_DELTA_NANOS,
            novelAutoScrollFrameDeltaNanos(1_000_000_000L, 3_000_000_000L),
        )
    }

    @Test
    fun stepUsesActualFrameDeltaDensityAndClampsHugeStep() {
        val normalStep =
            novelAutoScrollStepPx(
                frameDeltaNanos = 16_666_667L,
                dpPerSecond = NovelAutoScrollSpeed.NORMAL.dpPerSecond,
                density = 3f,
            )
        assertEquals(1.4, normalStep.toDouble(), 0.001)

        val highRefreshStep =
            novelAutoScrollStepPx(
                frameDeltaNanos = 8_333_333L,
                dpPerSecond = NovelAutoScrollSpeed.NORMAL.dpPerSecond,
                density = 3f,
            )
        assertTrue(highRefreshStep > 0f)
        assertTrue(highRefreshStep < normalStep)

        val maxStep = NovelAutoScrollSpeed.NORMAL.dpPerSecond * 3f * 0.05f
        assertEquals(
            maxStep.toDouble(),
            novelAutoScrollStepPx(
                frameDeltaNanos = 5_000_000_000L,
                dpPerSecond = NovelAutoScrollSpeed.NORMAL.dpPerSecond,
                density = 3f,
            ).toDouble(),
            0.001,
        )
        assertEquals(0.0, novelAutoScrollStepPx(0L, 28f, 3f).toDouble(), 0.0)
        assertEquals(0.0, novelAutoScrollStepPx(16_666_667L, 0f, 3f).toDouble(), 0.0)
        assertEquals(0.0, novelAutoScrollStepPx(16_666_667L, 28f, 0f).toDouble(), 0.0)
        assertEquals(0.0, novelAutoScrollStepPx(16_666_667L, Float.NaN, 3f).toDouble(), 0.0)
        assertEquals(0.0, novelAutoScrollStepPx(16_666_667L, 28f, Float.MAX_VALUE).toDouble(), 0.0)
        assertEquals(
            0.0,
            novelAutoScrollStepPx(16_666_667L, 28f, Float.POSITIVE_INFINITY).toDouble(),
            0.0,
        )
    }

    @Test
    fun customSpeedUsesActualFrameTimeAcrossTheWholeRange() {
        for (speed in listOf(1f, 18f, 28f, 42f, 200f)) {
            val step = novelAutoScrollStepPx(20_000_000L, speed, 2f)
            assertEquals(speed * 0.04, step.toDouble(), 0.0001)
        }
        assertEquals(0.0, novelAutoScrollStepPx(20_000_000L, 0.5f, 2f).toDouble(), 0.0)
        assertEquals(0.0, novelAutoScrollStepPx(20_000_000L, 201f, 2f).toDouble(), 0.0)
        assertEquals(NovelAutoScrollSpeed.NORMAL, NovelAutoScrollSpeed.fromId(-1))
        assertEquals(NovelAutoScrollSpeed.CUSTOM, NovelAutoScrollSpeed.fromId(3))
    }

    @Test
    fun maximumSpeedClampsStallsAndMatchesRefreshRates() {
        val maxStep =
            novelAutoScrollStepPx(
                novelAutoScrollFrameDeltaNanos(1_000_000_000L, 3_000_000_000L),
                200f,
                1f,
            )
        assertEquals(10.0, maxStep.toDouble(), 0.0001)
        for (hz in listOf(60, 120)) {
            var distance = 0.0
            var previous = 1_000_000_000L
            for (frame in 1..hz) {
                val now = 1_000_000_000L + frame * 1_000_000_000L / hz
                val delta = novelAutoScrollFrameDeltaNanos(previous, now)
                distance += novelAutoScrollStepPx(delta, 200f, 1f)
                previous = now
            }
            assertEquals(200.0, distance, 0.001)
        }
    }

    @Test
    fun interactionGateOnlyCountsEffectiveMovementAtLowFrequency() {
        val gate = NovelAutoScrollInteractionGate()
        val start = 1_000_000_000L

        assertFalse(shouldNotifyNovelAutoScrollInteraction(0f, start, gate))
        assertFalse(shouldNotifyNovelAutoScrollInteraction(-2f, start + 1L, gate))
        assertTrue(shouldNotifyNovelAutoScrollInteraction(1f, start, gate))

        var reports = 1
        val frameNanos = 16_666_667L
        for (frame in 1..600) {
            if (shouldNotifyNovelAutoScrollInteraction(1f, start + frameNanos * frame, gate)) {
                reports++
            }
        }
        assertEquals(1L, reports.toLong())

        assertFalse(
            shouldNotifyNovelAutoScrollInteraction(
                1f,
                start + NOVEL_AUTO_SCROLL_INTERACTION_INTERVAL_NANOS - 1L,
                gate,
            ),
        )
        assertTrue(
            shouldNotifyNovelAutoScrollInteraction(
                1f,
                start + NOVEL_AUTO_SCROLL_INTERACTION_INTERVAL_NANOS,
                gate,
            ),
        )
        assertFalse(
            shouldNotifyNovelAutoScrollInteraction(
                1f,
                start + NOVEL_AUTO_SCROLL_INTERACTION_INTERVAL_NANOS + frameNanos,
                gate,
            ),
        )
        assertTrue(
            shouldNotifyNovelAutoScrollInteraction(
                1f,
                start + NOVEL_AUTO_SCROLL_INTERACTION_INTERVAL_NANOS * 2L,
                gate,
            ),
        )
    }

    @Test
    fun chapterEndStopsOnlyWhenNoForwardScrollRemains() {
        assertTrue(shouldStopNovelAutoScrollAtEnd(consumedPx = 0f, canScrollForward = false))
        assertTrue(shouldStopNovelAutoScrollAtEnd(consumedPx = -0.5f, canScrollForward = false))
        assertFalse(shouldStopNovelAutoScrollAtEnd(consumedPx = 0.5f, canScrollForward = false))
        assertFalse(shouldStopNovelAutoScrollAtEnd(consumedPx = 0f, canScrollForward = true))
    }
}
