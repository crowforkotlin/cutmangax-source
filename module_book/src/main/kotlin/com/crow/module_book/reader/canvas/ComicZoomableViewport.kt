package com.crow.module_book.reader.canvas

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class ZoomViewportAxis {
    HORIZONTAL_PAGER,
    VERTICAL_PAGER,
    VERTICAL_STRIP,
}

private const val MIN_ZOOM_SCALE = 1f
private const val MAX_ZOOM_SCALE = 4f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val DOUBLE_TAP_RESET_THRESHOLD = 1.05f
private const val ZOOM_ANIMATION_DURATION_MS = 220

internal data class ZoomTransform(
    val scale: Float,
    val offset: Offset,
) {
    companion object {
        val identity = ZoomTransform(1f, Offset.Zero)
    }
}

private class ZoomAnimationState {
    var job: Job? = null
}

/**
 * 漫画阅读器统一缩放与点击视口。
 *
 * - 未放大（`scale <= 1.01f`）时不消费单指拖动，保留 `LazyColumn`、`HorizontalPager`、
 *   `VerticalPager` 的原生滑动与回弹；
 * - 双指捏合以质心为锚点在 `1f..4f` 间缩放；
 * - 双击以点击位置为锚点在 `1f <-> 2.5f` 之间平滑切换；
 * - 放大期间，翻页模式在滑到主轴边缘且沿翻页方向继续拖动时把事件让给外层 Pager 翻页；
 *   条漫模式在垂直平移到边缘后把多余位移通过 [onVerticalScrollOverflow] 转给 `LazyColumn` 滚动。
 */
@Composable
fun ComicZoomableViewport(
    resetKey: Any,
    axis: ZoomViewportAxis,
    onTap: (Offset, IntSize) -> Unit,
    modifier: Modifier = Modifier,
    onVerticalScrollOverflow: ((Float) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val transform = remember { mutableStateOf(ZoomTransform.identity) }
    val animation = remember { ZoomAnimationState() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnOverflow by rememberUpdatedState(onVerticalScrollOverflow)

    fun stopZoomAnimation() {
        animation.job?.cancel()
        animation.job = null
    }

    fun animateZoomTo(target: ZoomTransform) {
        // 取消旧动画并从当前已绘制状态起步，避免快速双击或捏合中断时回弹。
        stopZoomAnimation()
        val start = transform.value
        if (start == target) return
        animation.job =
            scope.launch {
                // 单进度同时驱动缩放与位移，保证同一帧更新且终点精确落到目标值。
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = tween(ZOOM_ANIMATION_DURATION_MS),
                ) { progress, _ ->
                    transform.value = interpolateZoom(start, target, progress)
                }
                transform.value = target
            }
    }

    LaunchedEffect(resetKey, axis) {
        stopZoomAnimation()
        if (transform.value != ZoomTransform.identity) {
            transform.value = ZoomTransform.identity
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onSizeChanged { newSize ->
                    viewportSize = newSize
                    // 尺寸变化使旧动画目标失效，立即取消并约束到新边界。
                    stopZoomAnimation()
                    val current = transform.value
                    val clamped =
                        clampZoomTransform(
                            transform = current,
                            width = newSize.width.toFloat(),
                            height = newSize.height.toFloat(),
                        )
                    if (clamped != current) {
                        transform.value = clamped
                    }
                }.pointerInput(axis, resetKey) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            latestOnTap(tapOffset, viewportSize)
                        },
                        onDoubleTap = { tapOffset ->
                            val width = viewportSize.width.toFloat()
                            val height = viewportSize.height.toFloat()
                            val target =
                                doubleTapTarget(
                                    current = transform.value,
                                    tapOffset = tapOffset,
                                    width = width,
                                    height = height,
                                )
                            if (target != null) {
                                animateZoomTo(target)
                            }
                        },
                    )
                }.pointerInput(axis, resetKey) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoomGestureActive = false
                        // 以按下为起点的净位移判断接管，避免来回抖动按路程累加后误触发。
                        var netPan = Offset.Zero
                        var panTakenOver = false

                        while (true) {
                            val event = awaitPointerEvent()
                            var pressedCount = 0
                            for (change in event.changes) {
                                if (change.pressed) pressedCount++
                            }
                            if (pressedCount == 0) break

                            val width = viewportSize.width.toFloat()
                            val height = viewportSize.height.toFloat()
                            val current = transform.value

                            if (pressedCount >= 2) {
                                zoomGestureActive = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)

                                // 仅在真实变化时接管，避免静止双指每帧空转或打断动画。
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    stopZoomAnimation()
                                    val next =
                                        zoomByGesture(
                                            current = current,
                                            zoomChange = zoomChange,
                                            panChange = panChange,
                                            centroid = centroid,
                                            width = width,
                                            height = height,
                                        )
                                    if (next != current) {
                                        transform.value = next
                                    }
                                    for (change in event.changes) {
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } else if (current.scale > 1.01f && !zoomGestureActive) {
                                val rawPan = event.calculatePan()
                                val pan =
                                    if (panTakenOver) {
                                        // 接管后逐帧直接使用本次 pan，保持跟手与原有边界处理。
                                        rawPan
                                    } else {
                                        netPan += rawPan
                                        val excess = panExcessBeyondTouchSlop(netPan, touchSlop)
                                        if (excess != Offset.Zero) {
                                            panTakenOver = true
                                            stopZoomAnimation()
                                        }
                                        // 首次越过阈值只应用超出部分，避免大步拖动丢位移或一次补跳。
                                        excess
                                    }
                                if (pan != Offset.Zero) {
                                    val maxX = (width * (current.scale - 1f) / 2f).coerceAtLeast(0f)
                                    val maxY = (height * (current.scale - 1f) / 2f).coerceAtLeast(0f)

                                    val atLeftEdge = current.offset.x >= maxX - 1f && pan.x > 0f
                                    val atRightEdge = current.offset.x <= -maxX + 1f && pan.x < 0f
                                    val atTopEdge = current.offset.y >= maxY - 1f && pan.y > 0f
                                    val atBottomEdge = current.offset.y <= -maxY + 1f && pan.y < 0f

                                    val handOffToPager =
                                        when (axis) {
                                            ZoomViewportAxis.HORIZONTAL_PAGER ->
                                                (atLeftEdge || atRightEdge) && abs(pan.x) > abs(pan.y) * 1.15f
                                            ZoomViewportAxis.VERTICAL_PAGER ->
                                                (atTopEdge || atBottomEdge) && abs(pan.y) > abs(pan.x) * 1.15f
                                            ZoomViewportAxis.VERTICAL_STRIP -> false
                                        }

                                    if (!handOffToPager) {
                                        val nextX = (current.offset.x + pan.x).coerceIn(-maxX, maxX)
                                        val rawY = current.offset.y + pan.y
                                        val nextY = rawY.coerceIn(-maxY, maxY)
                                        val overflowY = rawY - nextY
                                        val nextOffset = Offset(nextX, nextY)
                                        if (nextOffset != current.offset) {
                                            transform.value = ZoomTransform(current.scale, nextOffset)
                                        }
                                        if (axis == ZoomViewportAxis.VERTICAL_STRIP && overflowY != 0f) {
                                            latestOnOverflow?.invoke(overflowY)
                                        }
                                        for (change in event.changes) {
                                            if (change.positionChanged()) change.consume()
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val current = transform.value
                        scaleX = current.scale
                        scaleY = current.scale
                        translationX = current.offset.x
                        translationY = current.offset.y
                    },
            content = content,
        )
    }
}

internal fun clampZoomScale(scale: Float): Float = scale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)

internal fun clampZoomOffset(
    offset: Offset,
    width: Float,
    height: Float,
    scale: Float,
): Offset {
    if (scale <= MIN_ZOOM_SCALE || width <= 0f || height <= 0f) return Offset.Zero
    val maxX = (width * (scale - 1f) / 2f).coerceAtLeast(0f)
    val maxY = (height * (scale - 1f) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}

internal fun clampZoomTransform(
    transform: ZoomTransform,
    width: Float,
    height: Float,
): ZoomTransform {
    val scale = clampZoomScale(transform.scale)
    return ZoomTransform(
        scale = scale,
        offset = clampZoomOffset(transform.offset, width, height, scale),
    )
}

internal fun doubleTapTarget(
    current: ZoomTransform,
    tapOffset: Offset,
    width: Float,
    height: Float,
): ZoomTransform? {
    if (width <= 0f || height <= 0f) return null
    val targetScale =
        if (current.scale > DOUBLE_TAP_RESET_THRESHOLD) {
            MIN_ZOOM_SCALE
        } else {
            DOUBLE_TAP_SCALE
        }
    if (targetScale <= MIN_ZOOM_SCALE) return ZoomTransform.identity
    // 复用捏合缩放路径，以点击点为质心保持锚点不漂移。
    return zoomByGesture(
        current = current,
        zoomChange = targetScale / current.scale,
        panChange = Offset.Zero,
        centroid = tapOffset,
        width = width,
        height = height,
    )
}

internal fun panExcessBeyondTouchSlop(
    netPan: Offset,
    touchSlop: Float,
): Offset {
    val distance = netPan.getDistance()
    if (distance <= touchSlop) return Offset.Zero
    return netPan * ((distance - touchSlop) / distance)
}

internal fun zoomByGesture(
    current: ZoomTransform,
    zoomChange: Float,
    panChange: Offset,
    centroid: Offset,
    width: Float,
    height: Float,
): ZoomTransform {
    val newScale = clampZoomScale(current.scale * zoomChange)
    val center = Offset(width / 2f, height / 2f)
    val ratio = newScale / current.scale
    val rawOffset =
        if (centroid != Offset.Unspecified) {
            (centroid - center) - ((centroid - center - current.offset) * ratio) + panChange
        } else {
            current.offset + panChange
        }
    return ZoomTransform(
        scale = newScale,
        offset = clampZoomOffset(rawOffset, width, height, newScale),
    )
}

internal fun interpolateZoom(
    start: ZoomTransform,
    target: ZoomTransform,
    fraction: Float,
): ZoomTransform {
    if (fraction <= 0f) return start
    if (fraction >= 1f) return target
    return ZoomTransform(
        scale = start.scale + (target.scale - start.scale) * fraction,
        offset =
            Offset(
                x = start.offset.x + (target.offset.x - start.offset.x) * fraction,
                y = start.offset.y + (target.offset.y - start.offset.y) * fraction,
            ),
    )
}
