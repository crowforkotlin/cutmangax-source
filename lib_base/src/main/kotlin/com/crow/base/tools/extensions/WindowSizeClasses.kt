package com.crow.base.tools.extensions

import android.content.Context
import android.content.res.Configuration

/**
 * 窗口尺寸分档，断点与 Material 3 的 WindowSizeClass 一致。
 *
 * 为什么不走 ScreenMatch 那套「按最小宽度等比缩放」：缩放会把控件和字号一起放大
 * （sw600dp 时 20dp 变成 33dp、15sp 变成 25sp），平板上整屏像被放大镜放大。
 * Material 的推荐做法是尺寸保持不变，靠分档调整留白和布局结构 —— animeko 就是
 * 只按 WindowSizeClass 切布局、间距用固定 dp 分档（16dp / 24dp）。
 *
 * 宽度、高度都取「当前窗口」的 dp 值：分屏、自由窗口、折叠屏展开后窗口会变，
 * 不要用 [Configuration.orientation] 判断。
 */
data class WindowSizeClass(val widthDp: Int, val heightDp: Int) {

    val isWidthCompact: Boolean get() = widthDp < WIDTH_MEDIUM

    val isWidthAtLeastMedium: Boolean get() = widthDp >= WIDTH_MEDIUM

    val isWidthAtLeastExpanded: Boolean get() = widthDp >= WIDTH_EXPANDED

    val isWidthAtLeastLarge: Boolean get() = widthDp >= WIDTH_LARGE

    val isWidthAtLeastExtraLarge: Boolean get() = widthDp >= WIDTH_EXTRA_LARGE

    val isHeightCompact: Boolean get() = heightDp < HEIGHT_MEDIUM

    val isHeightAtLeastMedium: Boolean get() = heightDp >= HEIGHT_MEDIUM

    val isHeightAtLeastExpanded: Boolean get() = heightDp >= HEIGHT_EXPANDED

    companion object {
        /** 手机竖屏与宽窗口的分界，也是底栏换侧栏的断点 */
        const val WIDTH_MEDIUM = 600
        const val WIDTH_EXPANDED = 840
        const val WIDTH_LARGE = 1200
        const val WIDTH_EXTRA_LARGE = 1600

        /** 高度不足这个值时视为「矮窗口」（手机横屏） */
        const val HEIGHT_MEDIUM = 480
        const val HEIGHT_EXPANDED = 900
    }
}

/**
 * 当前窗口的分档。
 *
 * screenWidthDp / screenHeightDp 在配置还没就绪时可能是 0，兜底成 1，
 * 避免落到「宽高都为 0」这种不可能但会误判的分支。
 */
fun Context.windowSizeClass(): WindowSizeClass = resources.configuration.windowSizeClass()

fun Configuration.windowSizeClass(): WindowSizeClass = WindowSizeClass(
    widthDp = screenWidthDp.coerceAtLeast(1),
    heightDp = screenHeightDp.coerceAtLeast(1),
)

// ---- 留白分档 ----
// 数值与 animeko 的 WindowSizeClasses.kt 一致：手机 16dp、宽窗口 24dp。
// 这里是 dp 数值（View 层用）；Compose 层的 Dp 版本见 MangaXAdaptive.kt。

val WindowSizeClass.paneHorizontalPaddingDp: Int get() = if (isWidthCompact) 16 else 24

val WindowSizeClass.paneVerticalPaddingDp: Int get() = if (isHeightCompact) 16 else 24

val WindowSizeClass.cardHorizontalPaddingDp: Int get() = if (isWidthCompact) 16 else 20

val WindowSizeClass.cardVerticalPaddingDp: Int get() = if (isHeightCompact) 16 else 20
