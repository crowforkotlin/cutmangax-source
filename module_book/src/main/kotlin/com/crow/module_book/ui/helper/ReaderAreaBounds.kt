package com.crow.module_book.ui.helper

import com.crow.module_book.model.entity.comic.reader.ReaderSetting

/**
 * 点击区域的边界计算。
 *
 * 与 Compose 阅读器画布 [com.crow.module_book.reader.canvas.resolveTapAction]
 * 使用同一套中区比例与纵向三等分规则，确保调节「中间区域宽度」时示意图与点击区域一致。
 *
 * 纵向仍是三等分：高度方向没有开放设置。
 */
object ReaderAreaBounds {
    /** 中间区宽度（像素）。 */
    fun centerWidth(width: Int): Int {
        if (width <= 0) return 0
        val ratio =
            ReaderSetting.mAreaRatio.coerceIn(
                ReaderSetting.MIN_AREA_RATIO,
                ReaderSetting.MAX_AREA_RATIO,
            ) / 100f
        return (width * ratio).toInt().coerceIn(1, (width - 2).coerceAtLeast(1))
    }

    /** 中间区左边界。 */
    fun centerLeft(width: Int): Int = (width - centerWidth(width)) / 2

    /** 中间区右边界。 */
    fun centerRight(width: Int): Int = centerLeft(width) + centerWidth(width)

    /** 纵向三等分的单行高度。 */
    fun rowHeight(height: Int): Int = height / 3
}
