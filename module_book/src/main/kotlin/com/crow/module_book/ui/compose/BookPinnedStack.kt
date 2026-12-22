package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max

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
class BookPinnedStackState {
    internal var buttonsHeightPx by mutableIntStateOf(0)
    internal var tabsHeightPx by mutableIntStateOf(0)
}

@Composable
fun rememberBookPinnedStackState(): BookPinnedStackState = remember { BookPinnedStackState() }

/** 列表里留给按钮行的占位：高度与真实按钮行一致 */
@Composable
fun BookButtonsSlot(state: BookPinnedStackState) {
    val density = LocalDensity.current
    Spacer(
        modifier =
            Modifier.height(
                if (state.buttonsHeightPx > 0) with(density) { state.buttonsHeightPx.toDp() } else 56.dp,
            ),
    )
}

/** 列表里留给标签行的占位 */
@Composable
fun BookTabsSlot(state: BookPinnedStackState) {
    val density = LocalDensity.current
    Spacer(
        modifier =
            Modifier.height(
                if (state.tabsHeightPx > 0) with(density) { state.tabsHeightPx.toDp() } else 48.dp,
            ),
    )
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
            color = MaterialTheme.colorScheme.background,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, slotTop(listState.layoutInfo, buttonsSlotIndex).coerceAtLeast(0)) }
                    .onSizeChanged { if (it.height != state.buttonsHeightPx) state.buttonsHeightPx = it.height },
        ) {
            buttons()
        }
        // 标签层：既不高于「按钮底部」，也不低于占位项当前位置 —— 两头都跟手
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset {
                        val info = listState.layoutInfo
                        val buttonsY = slotTop(info, buttonsSlotIndex).coerceAtLeast(0)
                        val tabsSlotY = slotTop(info, tabsSlotIndex)
                        IntOffset(0, max(buttonsY + state.buttonsHeightPx, tabsSlotY))
                    }.onSizeChanged { if (it.height != state.tabsHeightPx) state.tabsHeightPx = it.height },
        ) {
            tabs()
        }
    }
}

/**
 * 占位项相对列表可视区顶部的偏移。
 *
 * 占位已滚过顶之后没有可见项信息，返回 0（钉住）；还没进入可视区时返回一个很大的值，
 * 让上层画到看不见的地方。
 */
private fun slotTop(
    info: LazyListLayoutInfo,
    index: Int,
): Int {
    info.visibleItemsInfo.firstOrNull { it.index == index }?.let { return it.offset }
    val firstIndex = info.visibleItemsInfo.firstOrNull()?.index ?: 0
    return if (firstIndex > index) 0 else info.viewportSize.height + 1
}
