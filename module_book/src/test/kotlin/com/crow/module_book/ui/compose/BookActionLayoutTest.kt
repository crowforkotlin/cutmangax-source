package com.crow.module_book.ui.compose

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookActionLayoutTest {
    @Test
    fun keepsActionsTogetherWhenSpaceIsAvailable() {
        assertFalse(shouldStackBookActions(320, 120, 100, 8))
        assertFalse(shouldStackBookActions(228, 120, 100, 8))
        assertTrue(shouldStackBookActions(227, 120, 100, 8))
    }

    @Test
    fun stacksLongContentAndAvoidsWidthOverflow() {
        assertTrue(shouldStackBookActions(320, 120, 400, 8))
        assertTrue(shouldStackBookActions(320, Int.MAX_VALUE, 100, 8))
    }

    @Test
    fun keepsActionsTogetherWhenWidthIsUnbounded() {
        assertFalse(shouldStackBookActions(null, 120, 400, 8))
    }
}
