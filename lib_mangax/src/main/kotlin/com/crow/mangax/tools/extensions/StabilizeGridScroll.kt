package com.crow.mangax.tools.extensions

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

/**
 * 让网格在「离开组合再回来」和「视口尺寸变化」之后回到原来的滚动位置。
 *
 * 为什么不能只靠 [LazyGridState] 自带保存：返回时列表先以 0 项布局一帧，网格会丢掉位置；
 * 宽屏侧栏 / 窄屏底栏的显隐会改变视口尺寸，格子随之变大变小，像素偏移对不上原内容。
 * 因此保存的是「首个可见项的稳定标识」+「该项被滚动掉的比例」，比例跨尺寸有效。
 *
 * @param itemCount 当前条目数
 * @param keyAt 取第 index 条的稳定标识；分页尚未加载的位置返回 null
 * @param resetKey 数据被整体换掉的信号（排序 / 筛选）。它不是"清空记忆"这么简单：
 *   换排序后旧数据还会残留在列表里一帧，如果这段时间继续记录位置，就会把旧的首项
 *   当成新位置恢复——表现为"换排序后自动滚到某个条目"。所以在 resetKey 变化的头几百毫秒内
 *   既不记录也不恢复。
 */
@Composable
fun StabilizeGridScroll(
    state: LazyGridState,
    itemCount: Int,
    keyAt: (Int) -> Any?,
    resetKey: Any? = null,
) {
    var savedKey by rememberSaveable(resetKey) { mutableStateOf<String?>(null) }
    var savedFraction by rememberSaveable(resetKey) { mutableFloatStateOf(0f) }
    var viewport by remember { mutableIntStateOf(0) }

    // resetKey 变化后的窗口期内暂停记录与恢复（旧数据还在列表里，记录下来的位置是错的）
    var paused by remember(resetKey) { mutableStateOf(true) }
    LaunchedEffect(resetKey) {
        paused = true
        delay(500)
        paused = false
    }

    // 记录首个可见项：标识 + 被滚动掉的比例
    LaunchedEffect(state, resetKey) {
        snapshotFlow {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            Triple(state.firstVisibleItemIndex, first?.size?.height ?: 0, state.firstVisibleItemScrollOffset)
        }.collect { (index, height, offset) ->
            if (!paused && itemCount > 0 && index in 0 until itemCount) {
                savedKey = keyAt(index)?.toString()
                savedFraction = if (height > 0) offset.toFloat() / height else 0f
            }
        }
    }

    // 视口尺寸变化（宽或高）
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.viewportSize }
            .collect { size -> viewport = size.width * 10_000 + size.height }
    }

    // 数据回来 / 视口尺寸变化后按标识 + 比例定位
    LaunchedEffect(state, itemCount, viewport, resetKey) {
        if (paused) return@LaunchedEffect
        val key = savedKey ?: return@LaunchedEffect
        if (itemCount <= 0) return@LaunchedEffect
        val target = (0 until itemCount).firstOrNull { keyAt(it)?.toString() == key } ?: return@LaunchedEffect

        fun offsetNow(): Int {
            val height = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: 0
            return (savedFraction * height).toInt()
        }

        state.requestScrollToItem(target, offsetNow())
        withFrameNanos { }
        state.requestScrollToItem(target, offsetNow())
        delay(80)
        state.scrollToItem(target, offsetNow())
        delay(300)
        state.scrollToItem(target, offsetNow())
    }
}

/** [StabilizeGridScroll] 的单列版本：主页这类 LazyColumn / LazyRow */
@Composable
fun StabilizeListScroll(
    state: LazyListState,
    itemCount: Int,
    keyAt: (Int) -> Any?,
    resetKey: Any? = null,
) {
    var savedKey by rememberSaveable(resetKey) { mutableStateOf<String?>(null) }
    var savedFraction by rememberSaveable(resetKey) { mutableFloatStateOf(0f) }
    var viewport by remember { mutableIntStateOf(0) }

    var paused by remember(resetKey) { mutableStateOf(true) }
    LaunchedEffect(resetKey) {
        paused = true
        delay(500)
        paused = false
    }

    LaunchedEffect(state, resetKey) {
        snapshotFlow {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            Triple(state.firstVisibleItemIndex, first?.size ?: 0, state.firstVisibleItemScrollOffset)
        }.collect { (index, height, offset) ->
            if (!paused && itemCount > 0 && index in 0 until itemCount) {
                savedKey = keyAt(index)?.toString()
                savedFraction = if (height > 0) offset.toFloat() / height else 0f
            }
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.viewportSize }
            .collect { size -> viewport = size.width * 10_000 + size.height }
    }

    LaunchedEffect(state, itemCount, viewport, resetKey) {
        if (paused) return@LaunchedEffect
        val key = savedKey ?: return@LaunchedEffect
        if (itemCount <= 0) return@LaunchedEffect
        val target = (0 until itemCount).firstOrNull { keyAt(it)?.toString() == key } ?: return@LaunchedEffect

        fun offsetNow(): Int {
            val height = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
            return (savedFraction * height).toInt()
        }

        state.requestScrollToItem(target, offsetNow())
        withFrameNanos { }
        state.requestScrollToItem(target, offsetNow())
        delay(80)
        state.scrollToItem(target, offsetNow())
        delay(300)
        state.scrollToItem(target, offsetNow())
    }
}
