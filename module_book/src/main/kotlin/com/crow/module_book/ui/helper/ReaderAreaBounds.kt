package com.crow.module_book.ui.helper

import com.crow.module_book.model.entity.comic.reader.ReaderSetting

/**
 * 点击区域的边界计算。
 *
 * 只有这一处算边界，`ComicGestureTip`（真正判定点击落在哪个区）与
 * `ReaderGestureTipsView`（进入阅读时画的那张示意图）都从这里取，
 * 否则调了「中间区域宽度」之后示意图会与实际能点的范围对不上。
 *
 * 纵向仍是三等分：高度方向没有开放设置。
 */
object ReaderAreaBounds {

    /** 中间区宽度（像素）。 */
    fun centerWidth(width: Int): Int {
        if (width <= 0) return 0
        val ratio = ReaderSetting.mAreaRatio.coerceIn(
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
