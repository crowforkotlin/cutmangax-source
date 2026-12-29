package com.crow.module_book.reader.canvas

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ComicZoomableViewportTest {
    @Test
    fun pinchZoomKeepsFocalPointAnchored() {
        val width = 1080f
        val height = 1920f
        val current = ZoomTransform(scale = 2f, offset = Offset(120f, -80f))
        val centroid = Offset(300f, 700f)
        val panChange = Offset(20f, -10f)
        val next =
            zoomByGesture(
                current = current,
                zoomChange = 1.5f,
                panChange = panChange,
                centroid = centroid,
                width = width,
                height = height,
            )
        assertEquals(3f, next.scale, 0.0001f)
        val center = Offset(width / 2f, height / 2f)
        val contentPoint = (centroid - center - current.offset) / current.scale
        val screenPoint = center + next.offset + contentPoint * next.scale
        assertOffsetEquals(centroid + panChange, screenPoint, 0.01f)
    }

    @Test
    fun doubleTapTargetKeepsTapPointAnchoredDuringAnimation() {
        val width = 1080f
        val height = 1920f
        val start = ZoomTransform.identity
        val tap = Offset(250f, 400f)
        val target = doubleTapTarget(start, tap, width, height)
        assertNotNull(target)
        target ?: return
        assertEquals(2.5f, target.scale, 0f)
        val center = Offset(width / 2f, height / 2f)
        val contentPoint = (tap - center - start.offset) / start.scale
        for (fraction in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val frame = interpolateZoom(start, target, fraction)
            val screenPoint = center + frame.offset + contentPoint * frame.scale
            assertOffsetEquals(tap, screenPoint, 0.01f)
        }
    }

    @Test
    fun doubleTapOnZoomedViewportResetsExactly() {
        val current = ZoomTransform(scale = 2.5f, offset = Offset(300f, -200f))
        val target = doubleTapTarget(current, Offset(400f, 500f), 1080f, 1920f)
        assertEquals(ZoomTransform.identity, target)
        val thresholdZoomIn =
            doubleTapTarget(
                current = ZoomTransform(scale = 1.05f, offset = Offset.Zero),
                tapOffset = Offset(540f, 960f),
                width = 1080f,
                height = 1920f,
            )
        assertEquals(2.5f, thresholdZoomIn!!.scale, 0f)
    }

    @Test
    fun clampZoomOffsetLimitsToBounds() {
        val width = 1000f
        val height = 800f
        val scale = 3f
        val maxX = width * (scale - 1f) / 2f
        val maxY = height * (scale - 1f) / 2f
        assertOffsetEquals(
            Offset(maxX, maxY),
            clampZoomOffset(Offset(5000f, 5000f), width, height, scale),
        )
        assertOffsetEquals(
            Offset(-maxX, -maxY),
            clampZoomOffset(Offset(-5000f, -5000f), width, height, scale),
        )
        assertOffsetEquals(Offset.Zero, clampZoomOffset(Offset(10f, -10f), width, height, 1f))
        val clamped = clampZoomTransform(ZoomTransform(5f, Offset(9999f, -9999f)), width, height)
        assertEquals(4f, clamped.scale, 0f)
        assertOffsetEquals(Offset(1500f, -1200f), clamped.offset)
    }

    @Test
    fun invalidViewportSizeIsRejected() {
        assertOffsetEquals(Offset.Zero, clampZoomOffset(Offset(50f, 60f), 0f, 100f, 2f))
        assertOffsetEquals(Offset.Zero, clampZoomOffset(Offset(50f, 60f), 100f, -1f, 2f))
        assertNull(doubleTapTarget(ZoomTransform.identity, Offset(10f, 10f), 0f, 100f))
        assertNull(doubleTapTarget(ZoomTransform.identity, Offset(10f, 10f), 100f, 0f))
        val clamped = clampZoomTransform(ZoomTransform(2f, Offset(50f, 60f)), 0f, 100f)
        assertEquals(2f, clamped.scale, 0f)
        assertOffsetEquals(Offset.Zero, clamped.offset)
    }

    @Test
    fun zoomScaleStaysWithinSupportedRange() {
        assertEquals(1f, clampZoomScale(0.25f), 0f)
        assertEquals(1f, clampZoomScale(1f), 0f)
        assertEquals(2.5f, clampZoomScale(2.5f), 0f)
        assertEquals(4f, clampZoomScale(8f), 0f)
        val zoomedOut =
            zoomByGesture(
                current = ZoomTransform(1.2f, Offset.Zero),
                zoomChange = 0.1f,
                panChange = Offset.Zero,
                centroid = Offset.Unspecified,
                width = 1000f,
                height = 1000f,
            )
        assertEquals(1f, zoomedOut.scale, 0f)
        assertOffsetEquals(Offset.Zero, zoomedOut.offset)
        val zoomedIn =
            zoomByGesture(
                current = ZoomTransform(3f, Offset.Zero),
                zoomChange = 2f,
                panChange = Offset.Zero,
                centroid = Offset.Unspecified,
                width = 1000f,
                height = 1000f,
            )
        assertEquals(4f, zoomedIn.scale, 0f)
    }

    @Test
    fun animationInterpolationKeepsEndpointsExact() {
        val start = ZoomTransform(2f, Offset(100f, -50f))
        val target = ZoomTransform.identity
        assertEquals(start, interpolateZoom(start, target, 0f))
        assertEquals(target, interpolateZoom(start, target, 1f))
        val middle = interpolateZoom(start, target, 0.5f)
        assertEquals(1.5f, middle.scale, 0.0001f)
        assertOffsetEquals(Offset(50f, -25f), middle.offset)
        val midMax = 1000f * (middle.scale - 1f) / 2f
        assertTrue(abs(middle.offset.x) <= midMax + 0.0001f)
    }

    @Test
    fun backAndForthJitterDoesNotAccumulatePastTouchSlop() {
        val touchSlop = 8f
        val frames =
            listOf(
                Offset(6f, 0f),
                Offset(-12f, 0f),
                Offset(12f, 0f),
                Offset(-12f, 0f),
                Offset(6f, 0f),
            )
        var netPan = Offset.Zero
        var accumulatedDistance = 0f
        for (pan in frames) {
            netPan += pan
            accumulatedDistance += pan.getDistance()
            assertEquals(Offset.Zero, panExcessBeyondTouchSlop(netPan, touchSlop))
        }
        // 往返路程已远超阈值，但净位移始终未越过阈值，不应触发接管。
        assertTrue(accumulatedDistance > touchSlop)
        assertTrue(netPan.getDistance() <= touchSlop)
    }

    @Test
    fun panTakeoverStartsOnlyAfterNetDisplacementExceedsSlop() {
        val touchSlop = 8f
        assertEquals(Offset.Zero, panExcessBeyondTouchSlop(Offset(8f, 0f), touchSlop))
        val diagonal = Offset(6f, 8f)
        val excess = panExcessBeyondTouchSlop(diagonal, touchSlop)
        // 方向保持 (0.6, 0.8)，长度恰为 10 - 8 = 2。
        assertOffsetEquals(Offset(1.2f, 1.6f), excess, 0.0001f)
    }

    @Test
    fun largeDragStepAppliesOnlyExcessWithoutJumpOrLoss() {
        val touchSlop = 8f
        val netPan = Offset(100f, 0f)
        val firstApplied = panExcessBeyondTouchSlop(netPan, touchSlop)
        // 大步拖动既不丢失整段位移，也不把阈值内的 8 一次性补跳。
        assertOffsetEquals(Offset(92f, 0f), firstApplied, 0.0001f)
        assertTrue(firstApplied.getDistance() > 0f)
        assertTrue(firstApplied.getDistance() < netPan.getDistance())
        // 逐帧累积时，首帧只走越界部分，后续帧原样叠加。
        val afterSecondFrame = firstApplied + Offset(3f, -4f)
        assertOffsetEquals(Offset(95f, -4f), afterSecondFrame, 0.0001f)
    }

    private fun assertOffsetEquals(
        expected: Offset,
        actual: Offset,
        delta: Float = 0.0001f,
    ) {
        assertEquals(expected.x, actual.x, delta)
        assertEquals(expected.y, actual.y, delta)
    }
}
