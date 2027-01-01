package com.crow.module_book.reader.novel

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/** 输入接管与待翻页状态共用一个持有者，避免手势与按键各自保留目标。 */
@Stable
internal class NovelPagingTurnState {
    private var progress by mutableStateOf(NovelTurnProgress())
    var gestureActive by mutableStateOf(false)
        private set

    val target get() = progress.target
    val overflow get() = progress.overflow
    val queued get() = progress.queued

    fun clear() {
        progress = NovelTurnProgress()
    }

    fun queue(direction: Int) {
        progress = progress.queue(direction)
    }

    fun request(
        context: NovelTurnContext,
        direction: Int,
    ): Int = apply(progress.request(context, direction))

    fun drain(context: NovelTurnContext): Int = apply(progress.drain(context))

    fun resume(context: NovelTurnContext): Int = apply(progress.resume(context))

    fun arrived(key: NovelPageKey?) {
        progress = progress.arrived(key)
    }

    fun interrupted(
        key: NovelPageKey,
        keepTarget: Boolean,
    ) {
        progress = progress.interrupted(key, keepTarget)
    }

    fun updateInput(
        dragged: Boolean,
        scrolling: Boolean,
        selection: Boolean,
    ) {
        if (dragged || selection) clear()
        if (dragged) {
            gestureActive = true
        } else if (!scrolling) {
            gestureActive = false
        }
    }

    private fun apply(update: NovelTurnUpdate): Int {
        progress = update.progress
        return update.chapterDelta
    }
}

/** 拖动后的惯性结束前仍由手势持有输入，避免点击和音量键补翻。 */
@Composable
internal fun NovelPagedInputEffects(
    pagerKey: PagerState,
    turns: NovelPagingTurnState,
    dragged: Boolean,
    scrolling: Boolean,
    selection: Boolean,
    registerKeyHandler: ((Int) -> Unit) -> Unit,
    onTurn: State<(Int) -> Unit>,
) {
    val latestRegister by rememberUpdatedState(registerKeyHandler)
    LaunchedEffect(turns, dragged, scrolling, selection) {
        turns.updateInput(dragged, scrolling, selection)
    }
    // 注册一次并读取最新回调，避免重组重复覆盖音量键处理器。
    LaunchedEffect(pagerKey) {
        latestRegister { direction -> onTurn.value(direction) }
    }
}

/** 点击区域与音量键交给同一个翻页入口，选区期间保留选区手势。 */
internal fun Modifier.novelPagedTapInput(
    pagerKey: PagerState,
    tapToPage: Boolean,
    tapZones: NovelTapZones,
    selectionActive: () -> Boolean,
    consumeSuppressedTap: () -> Boolean,
    toggleToolbar: () -> Unit,
    onTurn: (Int) -> Unit,
): Modifier =
    pointerInput(pagerKey, tapToPage, tapZones) {
        detectTapGestures { offset ->
            if (selectionActive() || consumeSuppressedTap()) return@detectTapGestures
            val direction = tapZones.direction(offset.x, offset.y, size.width, size.height)
            if (!tapToPage || direction == 0) toggleToolbar() else onTurn(direction)
        }
    }
