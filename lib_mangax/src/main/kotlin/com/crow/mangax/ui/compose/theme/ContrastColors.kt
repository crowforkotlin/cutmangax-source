package com.crow.mangax.ui.compose.theme

import kotlin.math.max
import kotlin.math.min

/**
 * 按不透明 sRGB 颜色计算文字对比度，避免主题种子色直接用于文字时与底色接近。
 */
internal object ContrastColors {
    private const val BLACK = -0x1000000
    private const val WHITE = -1
    private const val MIN_TEXT_RATIO = 4.5
    private val linear =
        DoubleArray(256) { channel ->
            val value = channel / 255.0
            if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }

    fun ratio(
        foreground: Int,
        background: Int,
    ): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    fun foregroundFor(background: Int): Int = if (ratio(BLACK, background) >= ratio(WHITE, background)) BLACK else WHITE

    fun textOn(
        foreground: Int,
        background: Int,
    ): Int {
        if (ratio(foreground, background) >= MIN_TEXT_RATIO) return foreground
        val target = foregroundFor(background)
        var low = 0
        var high = 255
        while (low < high) {
            val middle = (low + high) / 2
            if (ratio(blend(foreground, target, middle), background) >= MIN_TEXT_RATIO) {
                high = middle
            } else {
                low = middle + 1
            }
        }
        return blend(foreground, target, low)
    }

    private fun luminance(color: Int): Double =
        0.2126 * linear[(color shr 16) and 255] +
            0.7152 * linear[(color shr 8) and 255] +
            0.0722 * linear[color and 255]

    private fun blend(
        color: Int,
        target: Int,
        amount: Int,
    ): Int {
        fun channel(shift: Int): Int {
            val from = (color shr shift) and 255
            val to = (target shr shift) and 255
            return (from * (255 - amount) + to * amount + 127) / 255
        }
        return BLACK or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
