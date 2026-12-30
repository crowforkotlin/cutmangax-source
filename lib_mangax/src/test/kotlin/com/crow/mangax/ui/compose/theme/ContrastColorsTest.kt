package com.crow.mangax.ui.compose.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastColorsTest {
    @Test
    fun blackAndWhiteHaveMaximumContrast() {
        assertEquals(21.0, ContrastColors.ratio(0xff000000.toInt(), 0xffffffff.toInt()), 0.00001)
    }

    @Test
    fun textAtTheThresholdIsPreservedAndDarkerContrastIsAdjusted() {
        val white = 0xffffffff.toInt()
        val readable = 0xff767676.toInt()
        val unreadable = 0xff777777.toInt()
        assertTrue(ContrastColors.ratio(readable, white) >= 4.5)
        assertTrue(ContrastColors.ratio(unreadable, white) < 4.5)
        assertEquals(readable, ContrastColors.textOn(readable, white))
        val adjusted = ContrastColors.textOn(unreadable, white)
        assertTrue(ContrastColors.ratio(adjusted, white) >= 4.5)
    }

    @Test
    fun extremeAndMiddleBrightnessColorsRemainReadable() {
        val colors =
            listOf(
                0xff000000.toInt(),
                0xffffffff.toInt(),
                0xff757575.toInt(),
                0xff767676.toInt(),
                0xffff0000.toInt(),
                0xff00ff00.toInt(),
                0xff0000ff.toInt(),
                0xffffff00.toInt(),
                0xff00ffff.toInt(),
                0xffff00ff.toInt(),
            )
        for (background in colors) {
            assertTrue(ContrastColors.ratio(ContrastColors.foregroundFor(background), background) >= 4.5)
            for (foreground in colors) {
                val adjusted = ContrastColors.textOn(foreground, background)
                assertTrue(ContrastColors.ratio(adjusted, background) >= 4.5)
                assertEquals(adjusted, ContrastColors.textOn(adjusted, background))
            }
        }
    }
}
