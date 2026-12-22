package com.crow.module_book.reader.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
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
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class ZoomViewportAxis {
    HORIZONTAL_PAGER,
    VERTICAL_PAGER,
    VERTICAL_STRIP,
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
    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnOverflow by rememberUpdatedState(onVerticalScrollOverflow)

    LaunchedEffect(resetKey) {
        scaleAnim.snapTo(1f)
        offsetAnim.snapTo(Offset.Zero)
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
                .pointerInput(axis) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            latestOnTap(tapOffset, viewportSize)
                        },
                        onDoubleTap = { tapOffset ->
                            val width = viewportSize.width.toFloat()
                            val height = viewportSize.height.toFloat()
                            if (width <= 0f || height <= 0f) return@detectTapGestures
                            val currentScale = scaleAnim.value
                            val targetScale = if (currentScale > 1.05f) 1f else 2.5f
                            val targetOffset =
                                if (targetScale <= 1f) {
                                    Offset.Zero
                                } else {
                                    val center = Offset(width / 2f, height / 2f)
                                    val rel = tapOffset - center
                                    val contentPoint = (rel - offsetAnim.value) / currentScale
                                    val raw = rel - contentPoint * targetScale
                                    clampZoomOffset(raw, width, height, targetScale)
                                }
                            scope.launch {
                                launch { scaleAnim.animateTo(targetScale, tween(220)) }
                                launch { offsetAnim.animateTo(targetOffset, tween(220)) }
                            }
                        },
                    )
                }.pointerInput(axis) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoomGestureActive = false
                        var panAccumulated = 0f

                        do {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }
                            if (pressedChanges.isEmpty()) break

                            val w = viewportSize.width.toFloat()
                            val h = viewportSize.height.toFloat()
                            val oldScale = scaleAnim.value
                            val oldOffset = offsetAnim.value

                            if (pressedChanges.size >= 2) {
                                zoomGestureActive = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val centroidDelta = event.calculateCentroidSize(useCurrent = false)

                                if (zoomChange != 1f || panChange != Offset.Zero || centroidDelta >= 0f) {
                                    val newScale = (oldScale * zoomChange).coerceIn(1f, 4f)
                                    val center = Offset(w / 2f, h / 2f)
                                    val ratio = newScale / oldScale
                                    val rawOffset =
                                        if (centroid != Offset.Unspecified) {
                                            (centroid - center) - ((centroid - center - oldOffset) * ratio) + panChange
                                        } else {
                                            oldOffset + panChange
                                        }
                                    val clamped = clampZoomOffset(rawOffset, w, h, newScale)
                                    scope.launch {
                                        scaleAnim.snapTo(newScale)
                                        offsetAnim.snapTo(clamped)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } else if (oldScale > 1.01f && !zoomGestureActive) {
                                val pan = event.calculatePan()
                                panAccumulated += pan.getDistance()
                                if (panAccumulated > touchSlop || pan != Offset.Zero) {
                                    val maxX = (w * (oldScale - 1f) / 2f).coerceAtLeast(0f)
                                    val maxY = (h * (oldScale - 1f) / 2f).coerceAtLeast(0f)

                                    val atLeftEdge = oldOffset.x >= maxX - 1f && pan.x > 0f
                                    val atRightEdge = oldOffset.x <= -maxX + 1f && pan.x < 0f
                                    val atTopEdge = oldOffset.y >= maxY - 1f && pan.y > 0f
                                    val atBottomEdge = oldOffset.y <= -maxY + 1f && pan.y < 0f

                                    val handOffToPager =
                                        when (axis) {
                                            ZoomViewportAxis.HORIZONTAL_PAGER ->
                                                (atLeftEdge || atRightEdge) && abs(pan.x) > abs(pan.y) * 1.15f
                                            ZoomViewportAxis.VERTICAL_PAGER ->
                                                (atTopEdge || atBottomEdge) && abs(pan.y) > abs(pan.x) * 1.15f
                                            ZoomViewportAxis.VERTICAL_STRIP -> false
                                        }

                                    if (!handOffToPager) {
                                        val nextX = (oldOffset.x + pan.x).coerceIn(-maxX, maxX)
                                        val rawY = oldOffset.y + pan.y
                                        val nextY = rawY.coerceIn(-maxY, maxY)
                                        val overflowY = rawY - nextY
                                        scope.launch {
                                            offsetAnim.snapTo(Offset(nextX, nextY))
                                        }
                                        if (axis == ZoomViewportAxis.VERTICAL_STRIP && overflowY != 0f) {
                                            latestOnOverflow?.invoke(overflowY)
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = scaleAnim.value
                        val o = offsetAnim.value
                        scaleX = s
                        scaleY = s
                        translationX = o.x
                        translationY = o.y
                    },
            content = content,
        )
    }
}

private fun clampZoomOffset(
    offset: Offset,
    width: Float,
    height: Float,
    scale: Float,
): Offset {
    if (scale <= 1f || width <= 0f || height <= 0f) return Offset.Zero
    val maxX = (width * (scale - 1f) / 2f).coerceAtLeast(0f)
    val maxY = (height * (scale - 1f) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}
