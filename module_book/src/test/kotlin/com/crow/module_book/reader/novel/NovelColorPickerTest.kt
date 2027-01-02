package com.crow.module_book.reader.novel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class NovelColorPickerTest {
    @Test
    fun hueMatchesTheDisplayedDegrees() {
        assertEquals(0f, hsvOf(0xffff0000.toInt()).first, 0.001f)
        assertEquals(120f, hsvOf(0xff00ff00.toInt()).first, 0.001f)
        assertEquals(240f, hsvOf(0xff0000ff.toInt()).first, 0.001f)
    }

    @Test
    fun openingAndConfirmingPreservesTheColor() {
        for (rgb in listOf(0x000000, 0xffffff, 0x777777, 0xffaa33, 0x34aa56, 0x0055ff, 0xba1298)) {
            val argb = rgb or 0xff000000.toInt()
            val (hue, saturation, value) = hsvOf(argb)
            assertEquals(argb, Color.hsv(hue, saturation, value).toArgb())
        }
    }
}
