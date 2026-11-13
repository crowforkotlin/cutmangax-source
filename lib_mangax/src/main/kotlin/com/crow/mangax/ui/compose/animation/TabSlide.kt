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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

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
    AnimatedContent(
        targetState = selectedIndex,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (
                slideInHorizontally(tween(TabEnterDuration, easing = LinearOutSlowInEasing)) {
                    direction * it / 4
                } + fadeIn(tween(TabEnterDuration, easing = LinearOutSlowInEasing))
            ) togetherWith (
                slideOutHorizontally(tween(TabExitDuration)) { -direction * it / 4 } +
                    fadeOut(tween(TabExitDuration))
            )
        },
        label = "tabSlide",
    ) { index ->
        content(index)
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
    val widthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    var previousKey by remember { mutableIntStateOf(tabKey) }
    val offset = remember { Animatable(0f) }
    LaunchedEffect(tabKey) {
        if (tabKey != previousKey) {
            // 往右切（下标变大）时条目从右侧滑回
            val direction = if (tabKey > previousKey) 1f else -1f
            previousKey = tabKey
            offset.snapTo(direction * widthPx / 8f)
            offset.animateTo(0f, tween(TabEnterDuration, easing = LinearOutSlowInEasing))
        }
    }
    return offset
}

private const val TabEnterDuration = 280
private const val TabExitDuration = 200
