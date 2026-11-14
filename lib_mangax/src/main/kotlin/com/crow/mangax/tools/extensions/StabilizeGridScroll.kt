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
 * 让网格在"离开组合再回来"和"视口尺寸变化"之后回到原来的滚动位置。
 *
 * 为什么不能只靠 [LazyGridState] 自带保存：
 * 1. 返回时列表先以 0 项布局一帧，网格会把自己的滚动位置丢掉；
 * 2. 视口尺寸会变（宽屏侧栏隐藏、窄屏底栏重新出现），格子随之变大或变小，
 *    而状态记的是像素偏移，直接复用就会偏出一个条目高度。
 *
 * 因此保存的是「首个可见项的稳定标识」+「该项被滚动掉的**比例**」。
 * 比例跨尺寸有效：格子变高时按比例换算成新的像素偏移即可。
 */
@Composable
fun StabilizeGridScroll(
    state: LazyGridState,
    itemCount: Int,
    keyAt: (Int) -> Any?,
) {
    var savedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var savedFraction by rememberSaveable { mutableFloatStateOf(0f) }
    var viewport by remember { mutableIntStateOf(0) }

    // 记录首个可见项：标识 + 被滚动掉的比例
    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            Triple(state.firstVisibleItemIndex, first?.size?.height ?: 0, state.firstVisibleItemScrollOffset)
        }.collect { (index, height, offset) ->
            if (itemCount > 0 && index in 0 until itemCount) {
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
    LaunchedEffect(state, itemCount, viewport) {
        val key = savedKey ?: return@LaunchedEffect
        if (itemCount <= 0) return@LaunchedEffect
        val target = (0 until itemCount).firstOrNull { keyAt(it)?.toString() == key } ?: return@LaunchedEffect

        fun applyOffset() {
            val height = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: 0
            val offset = (savedFraction * height).toInt()
            state.requestScrollToItem(target, offset)
        }

        applyOffset()
        withFrameNanos { }
        applyOffset()
        delay(80)
        state.scrollToItem(target, (savedFraction * (state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: 0)).toInt())
        delay(300)
        state.scrollToItem(target, (savedFraction * (state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: 0)).toInt())
    }
}

/** 单列版本：主页这类 LazyColumn / LazyRow */
@Composable
fun StabilizeListScroll(
    state: LazyListState,
    itemCount: Int,
    keyAt: (Int) -> Any?,
) {
    var savedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var savedFraction by rememberSaveable { mutableFloatStateOf(0f) }
    var viewport by remember { mutableIntStateOf(0) }

    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            Triple(state.firstVisibleItemIndex, first?.size ?: 0, state.firstVisibleItemScrollOffset)
        }.collect { (index, height, offset) ->
            if (itemCount > 0 && index in 0 until itemCount) {
                savedKey = keyAt(index)?.toString()
                savedFraction = if (height > 0) offset.toFloat() / height else 0f
            }
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.viewportSize }
            .collect { size -> viewport = size.width * 10_000 + size.height }
    }

    LaunchedEffect(state, itemCount, viewport) {
        val key = savedKey ?: return@LaunchedEffect
        if (itemCount <= 0) return@LaunchedEffect
        val target = (0 until itemCount).firstOrNull { keyAt(it)?.toString() == key } ?: return@LaunchedEffect
        fun offsetNow() = (savedFraction * (state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0)).toInt()
        state.requestScrollToItem(target, offsetNow())
        withFrameNanos { }
        state.requestScrollToItem(target, offsetNow())
        delay(80)
        state.scrollToItem(target, offsetNow())
        delay(300)
        state.scrollToItem(target, offsetNow())
    }
}
