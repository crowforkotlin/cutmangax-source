package com.crow.mangax.ui.compose.animation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

/** 双击判定状态：记录上一次点击的目的地与时间。 */
data class DestinationTapState(
    val route: String? = null,
    val tapMillis: Long = 0L,
    val pending: Boolean = false,
)

/** 双击判定结果：下一次状态与本次是否应触发回顶。 */
data class DestinationTapOutcome(
    val state: DestinationTapState,
    val shouldRetop: Boolean,
)

/**
 * 判定一次目的地点击。
 *
 * 首次点击（包括先切到新目的地）只记录；第二次必须落在同一项且该项已经选中，
 * 才触发回顶并清空状态，保证三击只触发一次。换目标或超时都从本次点击重新计时。
 */
fun resolveDestinationTap(
    state: DestinationTapState,
    route: String,
    isSelected: Boolean,
    nowMillis: Long,
    doubleTapTimeoutMillis: Long,
): DestinationTapOutcome {
    val elapsed = nowMillis - state.tapMillis
    val isSameDestination = state.pending && state.route == route && isSelected
    val isWithinTimeout = doubleTapTimeoutMillis > 0L && elapsed in 0L..doubleTapTimeoutMillis
    if (isSameDestination && isWithinTimeout) {
        return DestinationTapOutcome(state = DestinationTapState(), shouldRetop = true)
    }
    return DestinationTapOutcome(
        state = DestinationTapState(route = route, tapMillis = nowMillis, pending = true),
        shouldRetop = false,
    )
}

/**
 * 请求号变化时只响应一次回顶；初次组合以当前请求号初始化，避免重放旧事件。
 */
@Composable
fun RetopOnRequest(
    request: Int,
    scrollState: ScrollState,
) {
    RetopOnRequest(request) {
        // 未布局时 viewportSize 为 0，空列表或已在顶部时不启动挂起动画。
        if (scrollState.value > 0 && scrollState.maxValue > 0 && scrollState.viewportSize > 0) {
            scrollState.animateScrollTo(0)
        }
    }
}

/** 排序或筛选时固定当前行和像素偏移，避免网格按旧作品的标识追到新位置。 */
fun LazyGridState.retainVisiblePosition() {
    requestScrollToItem(firstVisibleItemIndex, firstVisibleItemScrollOffset)
}

/**
 * 网格回顶：空列表、尚未布局或已在顶部时直接跳过，避免挂起后误操作。
 */
@Composable
fun RetopOnRequest(
    request: Int,
    gridState: LazyGridState,
) {
    RetopOnRequest(request) {
        val layoutInfo = gridState.layoutInfo
        val hasMoved = gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        if (hasMoved && layoutInfo.totalItemsCount > 0 && layoutInfo.visibleItemsInfo.isNotEmpty()) {
            gridState.animateScrollToItem(0)
        }
    }
}

@Composable
private fun RetopOnRequest(
    request: Int,
    onRetop: suspend () -> Unit,
) {
    val latestOnRetop by rememberUpdatedState(onRetop)
    var handledRequest by remember { mutableIntStateOf(request) }
    LaunchedEffect(request) {
        if (request != handledRequest) {
            handledRequest = request
            latestOnRetop()
        }
    }
}
