package com.crow.mangax.ui.compose.animation

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

/**
 * 页面与标签横向转场的共用参数。
 *
 * 外壳、设置子页和标签页必须共用同一组时长、位移幅度与缓动：
 * 进入稍慢（260ms）、退出稍快（200ms），位移只占整屏 1/6 作为方向提示。
 * 缓动统一取 Compose 默认的 FastOutSlowInEasing，与外壳和设置页既有节奏一致。
 */
const val PAGE_ENTER_DURATION = 260
const val PAGE_EXIT_DURATION = 200
const val PAGE_SLIDE_FRACTION = 6

/** 横向转场统一缓动，所有 tween 显式传入，避免遗漏时退回不同的默认值 */
val pageSlideEasing: Easing = FastOutSlowInEasing

/** 进入动画的共享 tween：260ms + 统一缓动 */
fun <T> pageEnterTween(): TweenSpec<T> = tween(PAGE_ENTER_DURATION, easing = pageSlideEasing)

/** 退出动画的共享 tween：200ms + 统一缓动 */
fun <T> pageExitTween(): TweenSpec<T> = tween(PAGE_EXIT_DURATION, easing = pageSlideEasing)

/** 页面或标签的切换方向，只表达语义，具体像素符号由布局方向决定 */
enum class SlideDirection {
    FORWARD,
    BACKWARD,
}

/** 按下标或标签键的大小判断方向：变大是前进，变小是返回 */
fun slideDirection(
    from: Int,
    to: Int,
): SlideDirection = if (to > from) SlideDirection.FORWARD else SlideDirection.BACKWARD

/** 用布尔语义显式表达方向：打开子页或压栈为前进，退回为返回 */
fun slideDirection(forward: Boolean): SlideDirection = if (forward) SlideDirection.FORWARD else SlideDirection.BACKWARD

/**
 * 计算横向转场偏移的符号。
 *
 * LTR 下前进时新内容从右侧进入（+）、旧内容向左侧退出（-），返回时相反；
 * RTL 下整体镜像一次。Compose 的 slideInHorizontally/slideOutHorizontally
 * 以及 graphicsLayer.translationX 都使用绝对像素，不随布局方向自动镜像，
 * 因此调用方传入布局方向后只在这里镜像一次，不要再乘一次方向。
 *
 * @param entering true 表示新内容进入（含 Animatable 从侧向滑回原位），false 表示旧内容退出
 */
fun slideOffsetSign(
    direction: SlideDirection,
    rtl: Boolean,
    entering: Boolean,
): Int {
    val forwardSign = if (rtl) -1 else 1
    val enterSign = if (direction == SlideDirection.FORWARD) forwardSign else -forwardSign
    return if (entering) enterSign else -enterSign
}

/** 进入或退出内容的横向整数像素偏移；fullWidth 为容器整宽，按共享分母换算 */
fun slideOffsetPx(
    fullWidth: Int,
    direction: SlideDirection,
    rtl: Boolean,
    entering: Boolean,
    fraction: Int = PAGE_SLIDE_FRACTION,
): Int = slideOffsetSign(direction, rtl, entering) * (fullWidth / fraction)

/** 与整数版本对应的浮点偏移，供 Animatable 与 graphicsLayer 位移使用 */
fun slideOffsetPx(
    extentPx: Float,
    direction: SlideDirection,
    rtl: Boolean,
    entering: Boolean,
    fraction: Int = PAGE_SLIDE_FRACTION,
): Float = slideOffsetSign(direction, rtl, entering) * (extentPx / fraction)
