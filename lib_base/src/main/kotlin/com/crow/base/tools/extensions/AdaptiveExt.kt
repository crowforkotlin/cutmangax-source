package com.crow.base.tools.extensions

import android.content.Context

/**
 * 窗口尺寸相关的便捷判断。
 *
 * 分档只在 [WindowSizeClass] 里定义一处，这里全部委托过去：
 * 以前 `isWide` 自己写 600dp、`isCompactHeight` 自己写 600dp，
 * 两处阈值容易改漏，也不方便表达「宽中等 + 高紧凑」这类组合条件。
 */
object BaseWindowSize {

    /** Material 3 的 medium 断点（600dp），保留常量方便旧代码引用 */
    const val MEDIUM_WIDTH_DP = WindowSizeClass.WIDTH_MEDIUM

    /** 当前窗口宽度（dp） */
    fun widthDp(context: Context): Int = context.windowSizeClass().widthDp

    /** 当前窗口高度（dp） */
    fun heightDp(context: Context): Int = context.windowSizeClass().heightDp

    /** 屏幕最短边（dp）：不随当前方向变化，用来区分「手机」和「平板/折叠屏」 */
    fun smallestWidthDp(context: Context): Int = context.resources.configuration.smallestScreenWidthDp

    /**
     * 是否为宽窗口（宽度 ≥ medium）。
     *
     * 宽窗口下底部导航栏会换成侧边导航栏：横屏时屏幕高度本来就紧张，
     * 再占一条底栏会把列表压成一条缝。
     */
    fun isWide(context: Context): Boolean = context.windowSizeClass().isWidthAtLeastMedium

    /**
     * 是否为大屏设备（平板、折叠屏展开态）。
     *
     * 与 [isWide] 的区别：这里看设备本身而不是当前窗口。
     * 「要不要锁方向」必须用这个 —— 手机横屏时窗口宽度也 ≥ 600dp，
     * 但它是手机，仍然需要锁方向的逻辑。
     */
    fun isLargeScreen(context: Context): Boolean = smallestWidthDp(context) >= MEDIUM_WIDTH_DP

    /** 是否为矮窗口（手机横屏、折叠屏展开后的横屏），判断依据是 Material 3 的 height compact */
    fun isCompactHeight(context: Context): Boolean = context.windowSizeClass().isHeightCompact
}
