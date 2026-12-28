package com.crow.mangax.ui.compose.animation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** 横滑提交阈值：至少拖动该距离，或达到快速轻扫速度。 */
internal const val TAB_SWIPE_DISTANCE_DP = 48f

internal const val TAB_SWIPE_VELOCITY_DP_PER_SECOND = 400f

internal enum class TabSwipeAxis {
    None,
    Horizontal,
    Vertical,
}

/** 先过触摸阈值，再按主方向锁定；斜向和竖向交给子节点或父层处理。 */
internal fun tabSwipeAxis(
    totalDx: Float,
    totalDy: Float,
    touchSlop: Float,
): TabSwipeAxis {
    val absDx = abs(totalDx)
    val absDy = abs(totalDy)
    if (absDx < touchSlop && absDy < touchSlop) return TabSwipeAxis.None
    return if (absDx >= touchSlop && absDx > absDy) TabSwipeAxis.Horizontal else TabSwipeAxis.Vertical
}

internal fun isValidTabTarget(
    selectedIndex: Int,
    tabCount: Int,
    targetIndex: Int,
): Boolean =
    selectedIndex in 0 until tabCount &&
        targetIndex in 0 until tabCount &&
        targetIndex != selectedIndex

/**
 * 根据横滑方向求相邻标签；RTL 下左右镜像。
 *
 * 到首尾向外滑返回 null，由调用方放行给外层；目标只可能是相邻项，不循环。
 */
internal fun tabSwipeTarget(
    selectedIndex: Int,
    tabCount: Int,
    deltaX: Float,
    rtl: Boolean,
): Int? {
    if (selectedIndex !in 0 until tabCount || deltaX == 0f) return null
    val towardNext = if (rtl) deltaX > 0f else deltaX < 0f
    val target = if (towardNext) selectedIndex + 1 else selectedIndex - 1
    return target.takeIf { isValidTabTarget(selectedIndex, tabCount, it) }
}

/** 将横向位移或速度投影到目标方向：正数朝目标，负数表示反拖。 */
internal fun tabSwipeProgressPx(
    selectedIndex: Int,
    targetIndex: Int,
    deltaX: Float,
    rtl: Boolean,
): Float {
    if (targetIndex == selectedIndex) return 0f
    val towardNext = targetIndex > selectedIndex
    val positiveX = if (rtl) towardNext else !towardNext
    return if (positiveX) deltaX else -deltaX
}

/** 松手判定：反拖或位移不足且速度不够时不切换。 */
internal fun shouldCommitTabSwipe(
    progressPx: Float,
    velocityPxPerSec: Float,
    distanceThresholdPx: Float,
    velocityThresholdPx: Float,
): Boolean {
    if (progressPx <= 0f) return false
    if (velocityPxPerSec <= -velocityThresholdPx) return false
    return progressPx >= distanceThresholdPx || velocityPxPerSec >= velocityThresholdPx
}

/**
 * 可复用的标签横滑 Modifier。
 *
 * 只在 Main 阶段识别一次手势：子节点先处理，已消费或竖向滚动时直接退出；
 * 内层可切时消费移动防止父层重复切换，首尾向外滑不消费以放行外层。
 * 回调与标签数量用 rememberUpdatedState 读取，pointerInput 不因切页重启。
 */
fun Modifier.tabSwipe(
    tabCount: Int,
    selectedIndex: Int,
    enabled: Boolean = true,
    onTabSelect: (Int) -> Unit,
): Modifier =
    composed {
        val rtlState = rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
        val densityState = rememberUpdatedState(LocalDensity.current)
        val enabledState = rememberUpdatedState(enabled)
        val countState = rememberUpdatedState(tabCount)
        val selectedState = rememberUpdatedState(selectedIndex)
        val selectState = rememberUpdatedState(onTabSelect)
        pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            // 复用同一个 VelocityTracker，每次按下时重置，避免普通点击也新建对象。
            val velocityTracker = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!enabledState.value) return@awaitEachGesture
                val pointerId = down.id
                val startX = down.position.x
                val startY = down.position.y
                velocityTracker.resetTracking()
                velocityTracker.addPosition(down.uptimeMillis, down.position)
                var locked = false
                var lockedSelected = -1
                var lockedTarget = -1
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (!enabledState.value) return@awaitEachGesture
                    // 多指、替换指针或主指针丢失时放弃本次识别，避免抢占缩放手势。
                    if (event.changes.size > 1) return@awaitEachGesture
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: return@awaitEachGesture
                    if (!change.pressed) {
                        // 取消或已被其他节点消费的抬起直接放弃，避免误提交。
                        if (change.isConsumed) return@awaitEachGesture
                        if (locked) {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val dx = change.position.x - startX
                            val progress =
                                tabSwipeProgressPx(lockedSelected, lockedTarget, dx, rtlState.value)
                            val velocityX = velocityTracker.calculateVelocity().x
                            val velocityProgress =
                                tabSwipeProgressPx(lockedSelected, lockedTarget, velocityX, rtlState.value)
                            val density = densityState.value
                            val distanceThreshold = with(density) { TAB_SWIPE_DISTANCE_DP.dp.toPx() }
                            val velocityThreshold =
                                with(density) { TAB_SWIPE_VELOCITY_DP_PER_SECOND.dp.toPx() }
                            change.consume()
                            // 手势途中选中项可能已变化，仅在与锁定时一致时提交，防止一次跳两页。
                            val currentSelected = selectedState.value
                            val canCommit =
                                currentSelected == lockedSelected &&
                                    isValidTabTarget(currentSelected, countState.value, lockedTarget) &&
                                    shouldCommitTabSwipe(
                                        progress,
                                        velocityProgress,
                                        distanceThreshold,
                                        velocityThreshold,
                                    )
                            if (canCommit) {
                                selectState.value(lockedTarget)
                            }
                        }
                        return@awaitEachGesture
                    }
                    // 子节点（横向列表、竖向滚动、下拉刷新等）已消费时不再参与。
                    if (change.isConsumed) return@awaitEachGesture
                    val dx = change.position.x - startX
                    val dy = change.position.y - startY
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    if (!locked) {
                        when (tabSwipeAxis(dx, dy, touchSlop)) {
                            TabSwipeAxis.None -> Unit
                            TabSwipeAxis.Vertical -> return@awaitEachGesture
                            TabSwipeAxis.Horizontal -> {
                                val selected = selectedState.value
                                val target = tabSwipeTarget(selected, countState.value, dx, rtlState.value)
                                if (target == null) return@awaitEachGesture
                                locked = true
                                lockedSelected = selected
                                lockedTarget = target
                                change.consume()
                            }
                        }
                    } else {
                        change.consume()
                    }
                }
            }
        }
    }
