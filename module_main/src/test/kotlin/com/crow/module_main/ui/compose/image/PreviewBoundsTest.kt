package com.crow.module_main.ui.compose.image

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewBoundsTest {
    @Test
    fun fitImageDoesNotPanIntoLetterboxing() {
        val bounds = PreviewBounds(100f, 100f, 200f, 50f)
        val result = bounds.transform(PreviewTransform(), 2f, 500f, 500f, 50f, 50f)
        assertEquals(2f, result.scale, 0f)
        assertEquals(50f, result.x, 0f)
        assertEquals(0f, result.y, 0f)
    }

    @Test
    fun zoomClampsAndResetClearsOffset() {
        val bounds = PreviewBounds(100f, 100f, 100f, 100f)
        val zoomed = bounds.transform(PreviewTransform(), 20f, -999f, 999f, 50f, 50f)
        assertEquals(PreviewTransform(4f, -150f, 150f), zoomed)
        assertEquals(PreviewTransform(), bounds.transform(zoomed, 0.1f, 0f, 0f, 50f, 50f))
    }

    @Test
    fun zoomKeepsFocalPointAndRejectsInvalidDimensions() {
        val bounds = PreviewBounds(100f, 100f, 100f, 100f)
        assertEquals(PreviewTransform(2f, 25f, 0f), bounds.transform(PreviewTransform(), 2f, 0f, 0f, 25f, 50f))
        assertEquals(PreviewTransform(), PreviewBounds(0f, 100f, 100f, 100f).transform(PreviewTransform(), 2f, 1f, 1f, 0f, 0f))
        assertEquals(PreviewTransform(), bounds.transform(PreviewTransform(), Float.NaN, 0f, 0f, 0f, 0f))
    }

    @Test
    fun tallImageInLandscapeOnlyPansOnOverflowingAxes() {
        val bounds = PreviewBounds(200f, 100f, 50f, 200f)
        val zoomed = bounds.transform(PreviewTransform(), 4f, 500f, -500f, 100f, 50f)
        assertEquals(PreviewTransform(4f, 0f, -150f), zoomed)
        assertEquals(0f.toBits(), zoomed.x.toBits())
    }

    @Test
    fun repeatedZoomAndPanReturnsCanonicalIdentity() {
        val bounds = PreviewBounds(200f, 100f, 200f, 100f)
        val first = bounds.transform(PreviewTransform(), 2f, 20f, -10f, 100f, 50f)
        val second = bounds.transform(first, 1.5f, 5f, 5f, 100f, 50f)
        assertEquals(PreviewTransform(3f, 35f, -10f), second)
        val reset = bounds.transform(second, 0.1f, -100f, -100f, 0f, 0f)
        assertEquals(PreviewTransform(), reset)
        assertEquals(0f.toBits(), reset.x.toBits())
        assertEquals(0f.toBits(), reset.y.toBits())
    }

    @Test
    fun invalidGestureComponentsDoNotPolluteOffsets() {
        val bounds = PreviewBounds(100f, 100f, 100f, 100f)
        val result = bounds.transform(PreviewTransform(), 2f, Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, Float.NaN)
        assertEquals(PreviewTransform(2f, 0f, 0f), result)
    }
}
