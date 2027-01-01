package com.crow.module_book.reader.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.module_book.R

/**
 * 阅读器控件层。
 *
 * **这个根 Box 刻意不加任何 pointerInput / clickable**：一旦根节点消费触摸，
 * ComposeView 作为 View 就会吃掉整屏事件，下层的 RecyclerView 再也收不到滑动与点击，
 * 翻页与缩放手势会全部失效。可交互的只有子元素（按钮、滑块、缩略图）。
 *
 * 控件显隐由 [ReaderChromeController.visible] 驱动，动画复刻旧实现的
 * `Slide(TOP) + Slide(BOTTOM) + Fade`，时长沿用 [BASE_ANIM_300L]。
 */
@Composable
fun ReaderChrome(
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
    onReverseVolumeKeyPageChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onInfoPositionChange: (Int) -> Unit,
    onInfoContentChange: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSettingsDismissed: () -> Unit,
    perComicModeRemember: Boolean? = null,
    onPerComicModeChange: (Boolean) -> Unit = {},
    onBookmarks: () -> Unit = {},
) {
    val duration = BASE_ANIM_300L.toInt()
    val chapterKey = controller.pageUrlsKey

    // 控件隐藏时清掉命中矩形：否则隐藏后点击原工具栏位置仍会被判成"命中控件"，
    // 表现为点击屏幕没有反应。
    LaunchedEffect(controller.visible) {
        if (!controller.visible) {
            controller.updateTopRect(null)
            controller.updateBottomRect(null)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 信息栏：四个角可选，关闭时不绘制。
        // 控件层展开时藏起来——顶栏会盖住顶部两个位置，底部滑块会盖住下面两个。
        if (!controller.visible) {
            ReaderChromeInfo(controller)
        }

        AnimatedVisibility(
            visible = controller.visible,
            enter = slideInVertically(animationSpec = tween(duration)) { -it } + fadeIn(tween(duration)),
            exit = slideOutVertically(animationSpec = tween(duration)) { -it } + fadeOut(tween(duration)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                title = controller.title,
                subtitle = controller.subtitle,
                onBack = onBack,
                onComment = onComment,
                onSettings = { controller.openSettings() },
                onPositioned = { controller.updateTopRect(it) },
                onBookmarks = onBookmarks,
            )
        }

        AnimatedVisibility(
            visible = controller.visible,
            enter = slideInVertically(animationSpec = tween(duration)) { it } + fadeIn(tween(duration)),
            exit = slideOutVertically(animationSpec = tween(duration)) { it } + fadeOut(tween(duration)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // 不再包 key 重建整栏：由底栏内部按章节/显隐重置预览，缩略条列表状态保持复用。
            ReaderBottomBar(
                page = controller.page,
                total = controller.total,
                pageUrls = controller.pageUrls,
                reverse = controller.reverse,
                onSeek = { target ->
                    // 提交时实时校验仍可见且仍是同一章，防止退出动画或换章后误跳页。
                    if (controller.visible && controller.pageUrlsKey == chapterKey) {
                        onSeek(target)
                    }
                },
                onPositioned = { controller.updateBottomRect(it) },
                chapterKey = controller.pageUrlsKey,
                active = controller.visible,
            )
        }
    }

    // 设置页是 ModalBottomSheet，独立于上面两个 AnimatedVisibility：
    // 它不参与控件层的命中矩形计算，开合也不影响阅读列表。
    ReaderSettingsSheet(
        visible = controller.settingsVisible,
        readingMode = controller.readingMode,
        perComicModeRemember = perComicModeRemember,
        brightness = controller.brightness,
        deviceDirection = controller.deviceDirection,
        areaRatio = controller.areaRatio,
        firstPageAlone = controller.firstPageAlone,
        readerTheme = controller.readerTheme,
        prefetchCount = controller.prefetchCount,
        area = controller.area,
        areaAnimation = controller.areaAnimation,
        scrollMode = controller.scrollMode,
        scrollValue = controller.scrollValue,
        volumeKeyPage = controller.volumeKeyPage,
        reverseVolumeKeyPage = controller.reverseVolumeKeyPage,
        keepScreenOn = controller.keepScreenOn,
        infoPosition = controller.infoPosition,
        infoShowPage = controller.infoShowPage,
        infoShowTime = controller.infoShowTime,
        infoShowProgress = controller.infoShowProgress,
        infoShowChapter = controller.infoShowChapter,
        onDismiss = {
            controller.closeSettings()
            // 弹层是独立窗口，盖住了 Activity 上的区域提示层；关掉后补放一次
            onSettingsDismissed()
        },
        onModePick = onModePick,
        onPerComicModeChange = onPerComicModeChange,
        onBrightnessChange = onBrightnessChange,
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
        onReverseVolumeKeyPageChange = onReverseVolumeKeyPageChange,
        onKeepScreenOnChange = onKeepScreenOnChange,
        onInfoPositionChange = onInfoPositionChange,
        onInfoContentChange = onInfoContentChange,
    )
}

@Composable
private fun BoxScope.ReaderChromeInfo(controller: ReaderChromeController) {
    val position = controller.infoPosition
    val showPage = controller.infoShowPage
    val showTime = controller.infoShowTime
    val showProgress = controller.infoShowProgress
    val showChapter = controller.infoShowChapter
    if (position !in 0..3 || !(showPage || showTime || showProgress || showChapter)) return
    ReaderInfoBar(
        position = position,
        showPage = showPage,
        showTime = showTime,
        showProgress = showProgress,
        showChapter = showChapter,
        page = if (showPage) controller.infoPage else 0,
        total = if (showPage) controller.infoTotal else 0,
        percent = if (showProgress) controller.infoPercent else 0,
        chapterIndex = if (showChapter) controller.infoChapterIndex else 0,
        chapterCount = if (showChapter) controller.infoChapterCount else 0,
        modifier =
            Modifier.align(
                when (position) {
                    1 -> Alignment.TopEnd
                    2 -> Alignment.BottomStart
                    3 -> Alignment.BottomEnd
                    else -> Alignment.TopStart
                },
            ),
    )
}

/** 中间点按切换工具栏，读屏需要独立节点才能发现该操作。 */
@Composable
internal fun BoxScope.ReaderControlsAccessibility(onToggle: () -> Unit) {
    val label = stringResource(R.string.book_reader_toggle_controls)
    Spacer(
        Modifier
            .align(Alignment.Center)
            .size(48.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick {
                    onToggle()
                    true
                }
            },
    )
}
