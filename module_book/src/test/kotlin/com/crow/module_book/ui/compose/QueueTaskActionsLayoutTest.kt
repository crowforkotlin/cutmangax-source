package com.crow.module_book.ui.compose

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 覆盖操作区同行与换行判定的宽度和字体缩放边界。 */
class QueueTaskActionsLayoutTest {
    @Test
    fun wideContainerKeepsActionsInlineAtNormalFont() {
        assertFalse(shouldStackQueueActions(widthDp = 300f, fontScale = 1f))
        assertFalse(shouldStackQueueActions(widthDp = 336f, fontScale = 1f))
    }

    @Test
    fun narrowContainerStacksActionsBelowThreshold() {
        assertTrue(shouldStackQueueActions(widthDp = 299.9f, fontScale = 1f))
        assertTrue(shouldStackQueueActions(widthDp = 296f, fontScale = 1f))
    }

    @Test
    fun largerFontRaisesThresholdProportionally() {
        assertTrue(shouldStackQueueActions(widthDp = 336f, fontScale = 1.3f))
        assertTrue(shouldStackQueueActions(widthDp = 374f, fontScale = 1.25f))
        assertFalse(shouldStackQueueActions(widthDp = 375f, fontScale = 1.25f))
    }

    @Test
    fun wideContainerRemainsInlineWithLargeFont() {
        assertFalse(shouldStackQueueActions(widthDp = 450f, fontScale = 1.5f))
        assertTrue(shouldStackQueueActions(widthDp = 449.9f, fontScale = 1.5f))
        assertFalse(shouldStackQueueActions(widthDp = 600f, fontScale = 2f))
        assertTrue(shouldStackQueueActions(widthDp = 599f, fontScale = 2f))
    }

    @Test
    fun smallOrInvalidFontScaleFallsBackToBaselineThreshold() {
        assertFalse(shouldStackQueueActions(widthDp = 300f, fontScale = 0.8f))
        assertTrue(shouldStackQueueActions(widthDp = 299f, fontScale = 0.8f))
        assertFalse(shouldStackQueueActions(widthDp = 300f, fontScale = 0f))
        assertFalse(shouldStackQueueActions(widthDp = 300f, fontScale = Float.NaN))
    }

    @Test
    fun invalidOrTinyContainerWidthStacksActions() {
        assertTrue(shouldStackQueueActions(widthDp = 0f, fontScale = 1f))
        assertTrue(shouldStackQueueActions(widthDp = -1f, fontScale = 1f))
        assertTrue(shouldStackQueueActions(widthDp = Float.NaN, fontScale = 1f))
    }
}
