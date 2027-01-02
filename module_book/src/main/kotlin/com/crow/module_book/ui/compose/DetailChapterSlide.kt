package com.crow.module_book.ui.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt

/** 展示目录的身份只在数据就绪后更新。 */
data class DetailChapterPageKey(
    val group: String,
    val groupIndex: Int,
    val page: Int,
)

internal fun detailPageDirection(
    from: DetailChapterPageKey,
    to: DetailChapterPageKey,
): Int =
    when {
        from.group != to.group -> to.groupIndex.compareTo(from.groupIndex)
        else -> to.page.compareTo(from.page)
    }

internal fun detailPageRevisionAfterCommit(
    revision: Int,
    previous: DetailChapterPageKey?,
    next: DetailChapterPageKey?,
    success: Boolean,
    requested: Boolean,
): Int = if (success && requested && previous != null && next != null && previous != next) revision + 1 else revision

internal data class DetailSlideTransition(
    val start: Map<DetailChapterPageKey, Float>,
    val target: Map<DetailChapterPageKey, Float>,
) {
    fun offset(
        key: DetailChapterPageKey,
        progress: Float,
    ): Float {
        val from = start[key] ?: return 0f
        return from + ((target[key] ?: from) - from) * progress
    }
}

/** 只保留仍可见的页面，反向切换从当前偏移继续。 */
internal fun nextDetailSlideTransition(
    offsets: Map<DetailChapterPageKey, Float>,
    old: DetailChapterPageKey,
    next: DetailChapterPageKey,
): DetailSlideTransition {
    val active = offsets.filter { (_, offset) -> abs(offset) < 0.9999f }.toMutableMap()
    if (active.isEmpty()) active[old] = 0f
    if (next !in active) {
        val direction =
            when {
                active.keys.all { detailPageDirection(it, next) > 0 } -> 1
                active.keys.all { detailPageDirection(it, next) < 0 } -> -1
                else -> detailPageDirection(old, next)
            }
        active[next] = if (direction > 0) active.values.max() + 1f else active.values.min() - 1f
    }
    val delta = -(active[next] ?: 0f)
    return DetailSlideTransition(active, active.mapValues { (_, offset) -> offset + delta })
}

internal fun detailSlideDuration(distance: Float): Int = (260f * abs(distance)).roundToInt().coerceIn(1, 360)

internal fun detailSlideRowCount(
    current: Int,
    previous: Int,
    sliding: Boolean,
): Int = if (sliding) maxOf(current, previous) else current

internal data class DetailChapterSnapshot(
    val key: DetailChapterPageKey?,
    val count: Int,
    val stateAt: (Int) -> ChapterItemState,
)

private class DetailChapterHistory {
    var current: DetailChapterSnapshot? = null
    var revision: Int = 0
    var grid: Boolean = false
    var descending: Boolean = false
    var slide: DetailChapterSlide? = null
}

class DetailChapterSlide internal constructor(
    internal val currentKey: DetailChapterPageKey?,
    internal val transition: DetailSlideTransition?,
    outgoing: List<DetailChapterSnapshot>,
    internal val grid: Boolean,
    internal val descending: Boolean,
) {
    internal var outgoing by mutableStateOf(outgoing)
    internal val progress = Animatable(if (transition != null) 0f else 1f)
    internal var active by mutableStateOf(transition != null)

    internal fun offset(key: DetailChapterPageKey): Float = transition?.offset(key, progress.value) ?: 0f
}

/** 仅提交了新的展示页时保留上一页快照，滚动状态始终由同一列表持有。 */
@Composable
internal fun rememberDetailChapterSlide(
    key: DetailChapterPageKey?,
    revision: Int,
    count: Int,
    grid: Boolean,
    descending: Boolean,
    stateAt: (Int) -> ChapterItemState,
): DetailChapterSlide {
    val history = remember { DetailChapterHistory() }
    val slide =
        remember(key, revision) {
            val old = history.current
            val direction = if (old?.key != null && key != null) detailPageDirection(old.key, key) else 0
            val animate =
                old != null && old.key != key && revision != history.revision && direction != 0 &&
                    history.grid == grid && history.descending == descending
            val previousSlide = history.slide
            val offsets =
                Snapshot.withoutReadObservation {
                    if (previousSlide?.active == true && previousSlide.transition != null) {
                        previousSlide.transition.start.keys
                            .associateWith { previousSlide.offset(it) }
                    } else {
                        emptyMap()
                    }
                }
            val transition =
                if (animate && old?.key != null && key != null) {
                    nextDetailSlideTransition(offsets, old.key, key)
                } else {
                    null
                }
            val snapshots = (previousSlide?.outgoing.orEmpty() + listOfNotNull(old)).associateBy { it.key }
            val outgoing =
                transition
                    ?.start
                    ?.keys
                    ?.filter { it != key }
                    ?.mapNotNull { snapshots[it] }
                    .orEmpty()
            DetailChapterSlide(key, transition, outgoing, grid, descending)
        }
    SideEffect {
        history.current = DetailChapterSnapshot(key, count, stateAt)
        history.revision = revision
        history.grid = grid
        history.descending = descending
        history.slide = slide
    }
    LaunchedEffect(slide, grid, descending) {
        if (slide.active && slide.grid == grid && slide.descending == descending) {
            val distance = slide.currentKey?.let { slide.transition?.start?.get(it) } ?: 0f
            slide.progress.animateTo(1f, tween(detailSlideDuration(distance), easing = FastOutSlowInEasing))
        }
        slide.active = false
        slide.outgoing = emptyList()
    }
    return slide
}

/** 两页共用同一进度，仅在绘制阶段读取位移。退场内容没有点击和读屏语义。 */
@Composable
internal fun DetailSlidingRow(
    slide: DetailChapterSlide?,
    hasCurrent: Boolean,
    row: Int,
    columns: Int,
    content: @Composable (previous: DetailChapterSnapshot?) -> Unit,
) {
    if (slide?.active != true) {
        if (hasCurrent) content(null)
        return
    }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val previous = slide.outgoing.filter { row < detailGridRowCount(it.count, columns) }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        val currentKey = slide.currentKey
        if (hasCurrent && currentKey != null) {
            Box(
                Modifier.fillMaxWidth().graphicsLayer {
                    translationX = size.width * direction * slide.offset(currentKey)
                },
            ) { content(null) }
        }
        previous.forEachIndexed { index, snapshot ->
            val pageKey = snapshot.key ?: return@forEachIndexed
            key(pageKey) {
                val sizeModifier = if (hasCurrent || index > 0) Modifier.matchParentSize() else Modifier.fillMaxWidth()
                Box(
                    sizeModifier
                        .graphicsLayer {
                            translationX = size.width * direction * slide.offset(pageKey)
                        }.clearAndSetSemantics { },
                ) { content(snapshot) }
            }
        }
    }
}
