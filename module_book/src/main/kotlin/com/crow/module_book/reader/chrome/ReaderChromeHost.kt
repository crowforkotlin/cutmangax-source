package com.crow.module_book.reader.chrome

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.platform.ComposeView
import com.crow.mangax.ui.compose.theme.MangaXTheme

/**
 * 把控件层挂到 Activity 的 [ComposeView] 上。
 *
 * 为什么包一层 [MangaXTheme]：Compose 侧的颜色来自 `mangaXColorScheme(seedColor, isDark, ...)`，
 * 它自己读偏好算色，不依赖 XML 主题。所以控件跟随用户主题只需要这一层，
 * 不需要 `module_book` 去引用 `:app` 里的 `MangaXThemeOverlay` / 预设样式表。
 *
 * 这也意味着：Activity 是否调用过 `setTheme`（XML 侧主题）与这里的取色互不影响。
 */
@OptIn(ExperimentalMaterial3Api::class)
fun ComposeView.setReaderChromeContent(
    controller: ReaderChromeController,
    onBack: () -> Unit,
    onComment: () -> Unit,
    onSeek: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onModePick: (Int) -> Unit,
    onDeviceDirectionPick: (Int) -> Unit,
    onAreaRatioChange: (Int) -> Unit,
    onFirstPageAloneChange: (Boolean) -> Unit,
    onReaderThemeChange: (Int) -> Unit,
    onPrefetchChange: (Int) -> Unit,
    onAreaChange: (Int) -> Unit,
    onAreaAnimationChange: (Boolean) -> Unit,
    onScrollModeChange: (Int) -> Unit,
    onScrollValueChange: (Int) -> Unit,
    onVolumeKeyPageChange: (Boolean) -> Unit,
    onInfoPositionChange: (Int) -> Unit,
    onInfoContentChange: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSettingsDismissed: () -> Unit,
    /** 阅读器当前是否深色（由 Activity 的 localNightMode 决定，不读全局设置） */
    darkTheme: Boolean,
) {
    setContent {
        MangaXTheme(darkTheme = darkTheme) {
            ReaderChrome(
                controller = controller,
                onBack = onBack,
                onComment = onComment,
                onSeek = onSeek,
                onBrightnessChange = onBrightnessChange,
                onModePick = onModePick,
                onDeviceDirectionPick = onDeviceDirectionPick,
                onAreaRatioChange = onAreaRatioChange,
                onFirstPageAloneChange = onFirstPageAloneChange,
                onReaderThemeChange = onReaderThemeChange,
                onPrefetchChange = onPrefetchChange,
                onAreaChange = onAreaChange,
                onAreaAnimationChange = onAreaAnimationChange,
                onScrollModeChange = onScrollModeChange,
                onScrollValueChange = onScrollValueChange,
                onVolumeKeyPageChange = onVolumeKeyPageChange,
                onInfoPositionChange = onInfoPositionChange,
                onInfoContentChange = onInfoContentChange,
                onSettingsDismissed = onSettingsDismissed,
            )
        }
    }
}
