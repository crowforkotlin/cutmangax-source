package com.crow.module_book.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.withoutVisualEffect
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults

/**
 * 详情页窄屏的「两层吸附」：按钮行常驻，标签行停在按钮下方。
 *
 * 需求要的是这两段互相独立地钉住，而 Compose 的 `stickyHeader` 只支持单层——
 * 第二个吸顶项会把第一个顶出去，所以这里自己在列表之上画一层，位置由列表里
 * 两个占位项（按钮占位、标签占位）的滚动偏移直接决定，不做任何时间动画，完全跟手：
 *
 * 下滑：元数据/按钮/简介/标签/列表一起上移 → 按钮到顶后钉住 → 简介与列表继续上移、
 *       把简介盖掉 → 标签到按钮下方后钉住 → 列表继续滑。
 * 上滑：标签随列表下移、离开吸附位（简介随之露出）→ 列表回到顶部时按钮也解锁、跟着下移，
 *       元数据重新出现。
 */
@Stable
class BookPinnedStackState internal constructor(
    viewportPx: Int,
    minimumContentPx: Int,
    defaultButtonsPx: Int,
    defaultTabsPx: Int,
) {
    private var viewportPx by mutableIntStateOf(viewportPx)
    private var minimumContentPx by mutableIntStateOf(minimumContentPx)
    private var defaultButtonsPx by mutableIntStateOf(defaultButtonsPx)
    private var defaultTabsPx by mutableIntStateOf(defaultTabsPx)
    internal var buttonsHeightPx by mutableIntStateOf(0)
    internal var tabsHeightPx by mutableIntStateOf(0)

    internal fun updateViewport(
        viewport: Int,
        minimum: Int,
        buttons: Int,
        tabs: Int,
    ) {
        viewportPx = viewport
        minimumContentPx = minimum
        defaultButtonsPx = buttons
        defaultTabsPx = tabs
    }

    internal val buttonsSlotPx: Int get() = buttonsHeightPx.takeIf { it > 0 } ?: defaultButtonsPx
    internal val tabsSlotPx: Int get() = tabsHeightPx.takeIf { it > 0 } ?: defaultTabsPx
    internal val pinEnabled: Boolean
        get() = canPinDetailStack(viewportPx, buttonsSlotPx, tabsSlotPx, minimumContentPx)
    internal val obstructionHeightPx: Int
        get() = if (pinEnabled) buttonsSlotPx + tabsSlotPx else 0
}

internal fun canPinDetailStack(
    viewport: Int,
    buttons: Int,
    tabs: Int,
    minimumContent: Int,
): Boolean = buttons > 0 && tabs > 0 && viewport - buttons - tabs >= minimumContent

@Composable
fun rememberBookPinnedStackState(viewportHeight: Dp): BookPinnedStackState {
    val density = LocalDensity.current
    val viewport = with(density) { viewportHeight.roundToPx() }
    val minimum = maxOf(with(density) { 96.dp.roundToPx() }, (viewport * 0.35f).toInt())
    val buttons = with(density) { 56.dp.roundToPx() }
    val tabs = with(density) { 48.dp.roundToPx() }
    val state = remember { BookPinnedStackState(viewport, minimum, buttons, tabs) }
    SideEffect { state.updateViewport(viewport, minimum, buttons, tabs) }
    return state
}

/** 列表处理越界输入，父层同时绘制列表和吸附层的回弹。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookDetailOverscrollBox(content: @Composable (OverscrollEffect?) -> Unit) {
    val effect = rememberOverscrollEffect()
    val inputEffect = remember(effect) { effect?.withoutVisualEffect() }
    Box(Modifier.fillMaxSize().clipToBounds().then(if (effect != null) Modifier.overscroll(effect) else Modifier)) {
        content(inputEffect)
    }
}

/** 占位始终保留，实际控件只在父层绘制一次。 */
@Composable
fun BookButtonsSlot(state: BookPinnedStackState) {
    val density = LocalDensity.current
    Spacer(Modifier.height(with(density) { state.buttonsSlotPx.toDp() }))
}

@Composable
fun BookTabsSlot(state: BookPinnedStackState) {
    val density = LocalDensity.current
    Spacer(Modifier.height(with(density) { state.tabsSlotPx.toDp() }))
}

/**
 * 叠在列表之上的两层吸附。
 *
 * @param buttonsSlotIndex 列表里按钮占位的下标
 * @param tabsSlotIndex 列表里标签占位的下标
 */
@Composable
fun BookPinnedStack(
    listState: LazyListState,
    state: BookPinnedStackState,
    buttonsSlotIndex: Int,
    tabsSlotIndex: Int,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
    tabs: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // 按钮层：到顶后钉在 0。
        // 位置在 layout 阶段直接读 listState.layoutInfo —— 不用 derivedStateOf 缓存，
        // 否则旋屏后（布局信息整体变化）会拿上一帧的旧偏移，出现吸附错位
        Surface(
            color = MangaXThemeDefaults.pageBackground,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset {
                        val top = slotTop(listState.layoutInfo, buttonsSlotIndex, state.buttonsSlotPx)
                        IntOffset(0, detailButtonsTop(top, state.pinEnabled))
                    }.onSizeChanged { if (it.height != state.buttonsHeightPx) state.buttonsHeightPx = it.height },
        ) {
            buttons()
        }
        // 标签层：既不高于「按钮底部」，也不低于占位项当前位置 —— 两头都跟手
        Surface(
            color = MangaXThemeDefaults.pageBackground,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset {
                        val info = listState.layoutInfo
                        val buttonsY = slotTop(info, buttonsSlotIndex, state.buttonsSlotPx)
                        val tabsSlotY = slotTop(info, tabsSlotIndex, state.tabsSlotPx)
                        IntOffset(0, detailTabsTop(buttonsY, state.buttonsSlotPx, tabsSlotY, state.pinEnabled))
                    }.onSizeChanged { if (it.height != state.tabsHeightPx) state.tabsHeightPx = it.height },
        ) {
            tabs()
        }
    }
}

/**
 * 占位项相对列表可视区顶部的偏移。
 *
 * 已滚出的占位返回负的自身高度，未进入的占位放到视口下方。
 * 空间足够时由绘制层将位置限制在吸附区。
 */
private fun slotTop(
    info: LazyListLayoutInfo,
    index: Int,
    height: Int,
): Int =
    detailSlotTop(
        info.visibleItemsInfo.firstOrNull { it.index == index }?.offset,
        info.visibleItemsInfo.firstOrNull()?.index ?: 0,
        index,
        height,
        info.viewportSize.height,
    )

internal fun detailSlotTop(
    offset: Int?,
    firstIndex: Int,
    index: Int,
    height: Int,
    viewport: Int,
): Int = offset ?: if (firstIndex > index) -height else viewport + 1

internal fun detailButtonsTop(
    top: Int,
    pin: Boolean,
): Int = if (pin) maxOf(0, top) else top

internal fun detailTabsTop(
    buttonTop: Int,
    buttonHeight: Int,
    tabsTop: Int,
    pin: Boolean,
): Int = if (pin) maxOf(maxOf(0, buttonTop) + buttonHeight, tabsTop) else tabsTop
