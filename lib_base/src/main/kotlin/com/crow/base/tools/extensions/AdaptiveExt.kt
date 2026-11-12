package com.crow.base.tools.extensions

import android.content.Context
import android.content.res.Configuration

/**
 * 窗口尺寸分档。
 *
 * 判断「宽窗口」用窗口宽度，而不是 [Configuration.orientation]：
 * 分屏、自由窗口、折叠屏展开后，方向与真实可用宽高会脱钩，
 * 只有宽度能反映这一屏实际能摆下多少内容。
 *
 * 断点取 Material 3 的 medium（600dp）：平板、折叠屏展开态、手机横屏都落在这里。
 */
object BaseWindowSize {

    /** Material 3 的 medium 断点，达到即视为宽窗口 */
    const val MEDIUM_WIDTH_DP = 600

    /** 当前窗口宽度（dp） */
    fun widthDp(context: Context): Int = context.resources.configuration.screenWidthDp

    /** 当前窗口高度（dp） */
    fun heightDp(context: Context): Int = context.resources.configuration.screenHeightDp

    /** 屏幕最短边（dp）：不随当前方向变化，用来区分「手机」和「平板/折叠屏」 */
    fun smallestWidthDp(context: Context): Int = context.resources.configuration.smallestScreenWidthDp

    /**
     * 是否为宽窗口。
     *
     * 宽窗口下底部导航栏会换成侧边导航栏：横屏时屏幕高度本来就紧张，
     * 再占一条底栏会把列表压成一条缝。
     */
    fun isWide(context: Context): Boolean = widthDp(context) >= MEDIUM_WIDTH_DP

    /**
     * 是否为大屏设备（平板、折叠屏展开态）。
     *
     * 与 [isWide] 的区别：这里看设备本身而不是当前窗口。
     * 「要不要锁方向」必须用这个 —— 手机横屏时窗口宽度也 ≥ 600dp，
     * 但它是手机，仍然需要锁方向的逻辑。
     */
    fun isLargeScreen(context: Context): Boolean = smallestWidthDp(context) >= MEDIUM_WIDTH_DP

    /** 是否为矮窗口（手机横屏、折叠屏展开后的横屏），判断依据同 Material 3 的 height compact */
    fun isCompactHeight(context: Context): Boolean = heightDp(context) < MEDIUM_WIDTH_DP
}
