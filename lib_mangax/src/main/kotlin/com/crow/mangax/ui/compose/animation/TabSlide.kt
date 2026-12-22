package com.crow.mangax.ui.compose.animation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * 标签页式的左右滑动：切换标签时新页从标签序号的增减方向滑入。
 *
 * 与外壳的一级页面转场区分开：标签页是「同一层里换内容」，位移更大（1/4 屏宽）、
 * 时长更短（280ms），这样切 Tab 有明确的左右节奏，而不会被误认成页面跳转。
 *
 * @param selectedIndex 当前选中的标签下标；内容按它切换
 */
@Composable
fun TabSlideContent(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    val activeIndex by rememberUpdatedState(selectedIndex)
    AnimatedContent(
        targetState = selectedIndex,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (
                slideInHorizontally(tween(TAB_ENTER_DURATION, easing = LinearOutSlowInEasing)) {
                    direction * it / 4
                } + fadeIn(tween(TAB_ENTER_DURATION, easing = LinearOutSlowInEasing))
            ) togetherWith (
                slideOutHorizontally(tween(TAB_EXIT_DURATION)) { -direction * it / 4 } +
                    fadeOut(tween(TAB_EXIT_DURATION))
            )
        },
        label = "tabSlide",
    ) { index ->
        // 退场页仍需绘制，但不再接受触摸或无障碍操作。新页不等待动画结束。
        val interaction =
            if (index == activeIndex) {
                Modifier
            } else {
                Modifier
                    .clearAndSetSemantics { }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            }
        Box(modifier = interaction, propagateMinConstraints = true) {
            content(index)
        }
    }
}

/**
 * 懒加载列表用的「标签切换滑入」位移。
 *
 * 详情页的章节列表和封面、简介同在一个 `LazyColumn` 里，没有独立页面容器可以整页滑动；
 * 强行整列滑动会把封面一起扫走，还会丢滚动位置。所以在条目上做：
 * 切标签的那一下，已渲染的条目从侧向滑回原位 —— 观感与整页滑动一致，布局与滚动位置都不动。
 *
 * @param tabKey 当前标签的标识（多个标签栏时把下标组合成一个数传入）
 * @return 可直接在 `Modifier.offset { }` 里读的横向位移（像素）
 */
@Composable
fun rememberTabSlideX(tabKey: Int): Animatable<Float, *> {
    val density = LocalDensity.current
    val widthPx =
        with(density) {
            LocalConfiguration.current.screenWidthDp.dp
                .toPx()
        }
    var previousKey by remember { mutableIntStateOf(tabKey) }
    val offset = remember { Animatable(0f) }
    LaunchedEffect(tabKey) {
        if (tabKey != previousKey) {
            // 往右切（下标变大）时条目从右侧滑回
            val direction = if (tabKey > previousKey) 1f else -1f
            previousKey = tabKey
            offset.snapTo(direction * widthPx / 8f)
            offset.animateTo(0f, tween(TAB_ENTER_DURATION, easing = LinearOutSlowInEasing))
        }
    }
    return offset
}

private const val TAB_ENTER_DURATION = 280
private const val TAB_EXIT_DURATION = 200

/**
 * 懒加载列表用的「标签切换淡入」。
 *
 * 与 [rememberTabSlideX] 配套：位移让条目从侧向滑回，透明度让它同时淡入，
 * 两项一起看起来才像「整块内容平滑换掉」，而不是硬切。
 */
@Composable
fun rememberTabAlpha(tabKey: Int): Animatable<Float, *> {
    var previousKey by remember { mutableIntStateOf(tabKey) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(tabKey) {
        if (tabKey != previousKey) {
            previousKey = tabKey
            alpha.snapTo(0.2f)
            alpha.animateTo(1f, tween(TAB_ENTER_DURATION, easing = LinearOutSlowInEasing))
        }
    }
    return alpha
}

/**
 * 一次标签切换的共享过渡状态：位移 + 淡入共用同一组动画值。
 *
 * 与逐条目各自持有动画不同，这里由调用方在**列表外层**创建一次、所有条目共用，
 * 于是整屏条目像一整块那样同时滑入淡入 —— 观感接近「容器动画」，
 * 而列表本身始终留在组合里，滚动位置不会丢（浏览页两个 pane 常驻的思路）。
 */
@Stable
class TabTransitionState internal constructor(
    internal val slideX: Animatable<Float, *>,
    internal val alpha: Animatable<Float, *>,
) {
    /** 当前横向位移（像素），可以放进 `Modifier.offset { }` 里读 */
    val offsetX: Float get() = slideX.value

    /** 当前透明度，可以放进 `Modifier.alpha()` / `graphicsLayer` 里读 */
    val opacity: Float get() = alpha.value
}

@Composable
fun rememberTabTransition(tabKey: Int): TabTransitionState {
    val density = LocalDensity.current
    val widthPx =
        with(density) {
            LocalConfiguration.current.screenWidthDp.dp
                .toPx()
        }
    var previousKey by remember { mutableIntStateOf(tabKey) }
    val slideX = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(tabKey) {
        if (tabKey != previousKey) {
            val direction = if (tabKey > previousKey) 1f else -1f
            previousKey = tabKey
            slideX.snapTo(direction * widthPx / 8f)
            alpha.snapTo(0.2f)
            launch {
                slideX.animateTo(0f, tween(TAB_ENTER_DURATION, easing = LinearOutSlowInEasing))
            }
            alpha.animateTo(1f, tween(TAB_ENTER_DURATION, easing = LinearOutSlowInEasing))
        }
    }
    return TabTransitionState(slideX, alpha)
}
