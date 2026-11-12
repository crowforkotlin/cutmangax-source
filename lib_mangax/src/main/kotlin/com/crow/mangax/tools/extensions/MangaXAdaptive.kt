package com.crow.mangax.tools.extensions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.base.tools.extensions.WindowSizeClass
import com.crow.base.tools.extensions.cardHorizontalPaddingDp
import com.crow.base.tools.extensions.cardVerticalPaddingDp
import com.crow.base.tools.extensions.paneHorizontalPaddingDp
import com.crow.base.tools.extensions.paneVerticalPaddingDp
import com.crow.base.tools.extensions.windowSizeClass

/**
 * Compose 里取当前窗口分档。
 *
 * 用 [LocalConfiguration] 而不是自己监听窗口尺寸：Activity 重建、分屏拖拽、
 * 折叠屏展开都会更新 Configuration，重组时这里自动拿到新值。
 *
 * 用法（与 animeko 一致）：
 * - 布局切换看 [WindowSizeClass.isWidthAtLeastMedium] / [WindowSizeClass.isHeightCompact]；
 * - 留白用下面的 `paneHorizontalPadding` / `cardHorizontalPadding`，不要再用 ScreenMatch 的缩放值。
 */
@Composable
fun rememberWindowSizeClass(): WindowSizeClass {
    val configuration = LocalConfiguration.current
    return remember(configuration) { configuration.windowSizeClass() }
}

/** 页面内容左右的留白：手机 16dp，宽窗口 24dp */
val WindowSizeClass.paneHorizontalPadding: Dp get() = paneHorizontalPaddingDp.dp

/** 页面内容上下的留白：矮窗口 16dp，正常 24dp */
val WindowSizeClass.paneVerticalPadding: Dp get() = paneVerticalPaddingDp.dp

/** 主滚动列表里卡片的左右留白 */
val WindowSizeClass.cardHorizontalPadding: Dp get() = cardHorizontalPaddingDp.dp

/** 主滚动列表里卡片的上下留白 */
val WindowSizeClass.cardVerticalPadding: Dp get() = cardVerticalPaddingDp.dp
