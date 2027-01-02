package com.crow.mangax.ui.compose.animation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/**
 * 标签页式的左右滑动：切换标签时新页从标签序号的增减方向滑入。
 *
 * 与设置子页共用同一套转场参数：位移为整屏 1/6、
 * 进入 260ms、退出 200ms，切 Tab 仍保留明确的左右节奏。
 *
 * @param selectedIndex 当前选中的标签下标；内容按它切换
 */
@Composable
fun TabSlideContent(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val activeIndex by rememberUpdatedState(selectedIndex)
    AnimatedContent(
        targetState = selectedIndex,
        modifier = modifier,
        transitionSpec = {
            val direction = slideDirection(initialState, targetState)
            (
                slideInHorizontally(pageEnterTween()) { width ->
                    slideOffsetPx(width, direction, isRtl, entering = true)
                } + fadeIn(pageEnterTween())
            ) togetherWith (
                slideOutHorizontally(pageExitTween()) { width ->
                    slideOffsetPx(width, direction, isRtl, entering = false)
                } + fadeOut(pageExitTween())
            )
        },
        label = "tabSlide",
    ) { index ->
        // 退场页仍需绘制，但不再接受触摸或无障碍操作。新页不等待动画结束。
        val interaction =
            if (index == activeIndex) {
                Modifier
            } else {
                Modifier.tabSlideInactiveInteraction()
            }
        Box(modifier = interaction, propagateMinConstraints = true) {
            content(index)
        }
    }
}

/** 非当前页拦截触摸并清掉无障碍语义，避免退场/离屏页面接收点击 */
private fun Modifier.tabSlideInactiveInteraction(): Modifier =
    clearAndSetSemantics { }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                }
            }
        }

/** 标签切换动画时长：与书架/浏览页内原有的 240ms 保持一致 */
internal const val TAB_SLIDE_DURATION_MS = 240

/** 完全离屏页面的隐藏偏移（单位：容器宽度），保证不会停在可视区边缘 */
private const val TAB_SLIDE_HIDDEN_OFFSET = 2f

/** 判断页面是否仍在可视区内的边缘容差，避免浮点误差把刚好离屏的页面重新拉回 */
private const val TAB_SLIDE_EDGE_EPSILON = 1e-4f

/**
 * 相邻标签的推进方向：下标增大为 1，减小为 -1，相同为 0。
 *
 * 只描述逻辑顺序；水平轴的 RTL 镜像交给 [tabSlideTranslationX] 统一处理，纵向不镜像。
 */
internal fun tabSlideDirection(
    fromIndex: Int,
    toIndex: Int,
): Int =
    when {
        toIndex > fromIndex -> 1
        toIndex < fromIndex -> -1
        else -> 0
    }

/** [TabSlidePager] 的位移轴；默认水平，侧栏一级页使用纵向 */
enum class TabSlideAxis {
    HORIZONTAL,
    VERTICAL,
}

/** 把逻辑偏移换算成 translationX 像素；纵向轴恒归零，避免切换轴后残留旧的横向位移 */
internal fun tabSlideTranslationX(
    offsetUnits: Float,
    widthPx: Float,
    isRtl: Boolean,
    axis: TabSlideAxis = TabSlideAxis.HORIZONTAL,
): Float {
    if (axis == TabSlideAxis.VERTICAL) return 0f
    return offsetUnits * widthPx * if (isRtl) -1f else 1f
}

/**
 * 把逻辑偏移（单位：容器高度）换算成 translationY 像素。
 *
 * 纵向切换按导航列表顺序决定上下方向，不随 RTL 镜像；水平轴恒归零。
 */
internal fun tabSlideTranslationY(
    offsetUnits: Float,
    heightPx: Float,
    axis: TabSlideAxis = TabSlideAxis.HORIZONTAL,
): Float {
    if (axis == TabSlideAxis.HORIZONTAL) return 0f
    return offsetUnits * heightPx
}

/** 一次切换期间，参与动画的页面在起止时刻的偏移（单位：容器当前轴的实测尺寸） */
internal data class TabSlideTransition(
    val startOffsets: Map<Int, Float>,
    val targetOffsets: Map<Int, Float>,
) {
    /** 按当前动画进度取页面偏移；不在本次过渡里的页面返回 null */
    fun offsetAt(
        index: Int,
        progress: Float,
    ): Float? = offsetAt(index) { progress }

    /** 静止页和未参与过渡的页面无需订阅动画进度。 */
    inline fun offsetAt(
        index: Int,
        progress: () -> Float,
    ): Float? {
        val start = startOffsets[index] ?: return null
        val target = targetOffsets[index] ?: return start
        if (start == target) return start
        return start + (target - start) * progress()
    }
}

/**
 * 计算下一次切换的过渡布局。
 *
 * 只保留当前仍可见的页面，并把它们视为一条相邻的整宽横带：
 * - 目标页已在横带中（快速反向/来回切换）：整条横带平移，让目标页归位，位置从当前偏移继续；
 * - 目标页不在横带中（首次访问或非相邻点击）：只把它接在前进方向的端点外侧一屏处，
 *   跳过中间页，因此不会闪出中间页，也不会出现空白；
 * - 所有页面共用同一进度和同一位移量，切入与退出始终同步、保持整宽相邻。
 */
internal fun nextTabSlideTransition(
    currentOffsets: Map<Int, Float>,
    oldSelected: Int,
    newSelected: Int,
): TabSlideTransition {
    if (newSelected == oldSelected) {
        val same = currentOffsets.ifEmpty { mapOf(oldSelected to 0f) }
        return TabSlideTransition(same, same)
    }
    // 只把仍可能出现在屏幕上的页面纳入横带；已经离屏的已访问页不参与，避免被拉回来穿过屏幕
    val active =
        currentOffsets
            .filter { (index, offset) ->
                index == oldSelected ||
                    (offset > -1f + TAB_SLIDE_EDGE_EPSILON && offset < 1f - TAB_SLIDE_EDGE_EPSILON)
            }.toMutableMap()
    if (oldSelected !in active) active[oldSelected] = 0f

    val direction = tabSlideDirection(oldSelected, newSelected)
    val newStart =
        if (newSelected in active) {
            active.getValue(newSelected)
        } else {
            // 非相邻点击时按可见横带端点追加，而不是按索引差拉长，避免中间页/空白
            val start =
                if (direction > 0) {
                    active.values.max() + 1f
                } else {
                    active.values.min() - 1f
                }
            active[newSelected] = start
            start
        }

    val delta = -newStart
    val start = active.toMap()
    val target = active.mapValues { (_, offset) -> offset + delta }
    return TabSlideTransition(startOffsets = start, targetOffsets = target)
}

@Stable
private class TabSlideLayout(
    val selectedIndex: Int,
    val transition: TabSlideTransition,
    val progress: Animatable<Float, AnimationVector1D>,
) {
    fun currentOffsets(): Map<Int, Float> {
        val value = progress.value
        return transition.startOffsets.mapValues { (index, start) ->
            val target = transition.targetOffsets[index] ?: start
            start + (target - start) * value
        }
    }

    fun moveTo(index: Int): TabSlideLayout {
        if (index == selectedIndex) return this
        val next = nextTabSlideTransition(currentOffsets(), selectedIndex, index)
        return TabSlideLayout(
            selectedIndex = index,
            transition = next,
            progress = Animatable(0f),
        )
    }

    companion object {
        fun initial(index: Int): TabSlideLayout {
            val only =
                TabSlideTransition(
                    startOffsets = mapOf(index to 0f),
                    targetOffsets = mapOf(index to 0f),
                )
            return TabSlideLayout(selectedIndex = index, transition = only, progress = Animatable(1f))
        }
    }
}

@Stable
private class TabSlidePagerState(
    initialIndex: Int,
) {
    var layout: TabSlideLayout = TabSlideLayout.initial(initialIndex)
        private set

    fun moveTo(index: Int): TabSlideLayout {
        val next = layout.moveTo(index)
        layout = next
        return next
    }
}

/**
 * 一级页面与页内标签共用的整宽相邻切换容器，默认沿水平轴移动。
 *
 * 已访问页面由调用方通过 [mountedIndices] 传入并常驻组合；本容器只负责布局与动画：
 * - 横向用 graphicsLayer 的 size.width、纵向用实测 size.height，适配侧栏、分屏和 RTL；
 * - 当前轴之外的分量恒写 0，且轴切换时重建过渡状态，旧方向偏移不会带入新方向，
 *   已挂载的页面子树仍由 key 保留组合状态；
 * - 位移只写在 graphicsLayer 的 lambda 里，进度读取不进入组合，避免每帧重组；
 * - 父容器裁剪，非当前页禁用点击与无障碍语义，避免离屏页命中。
 */
@Composable
fun TabSlidePager(
    selectedIndex: Int,
    mountedIndices: List<Int>,
    modifier: Modifier = Modifier,
    axis: TabSlideAxis = TabSlideAxis.HORIZONTAL,
    content: @Composable (Int) -> Unit,
) {
    // 轴变化时丢弃旧方向的过渡进度并回到当前页原点；挂载列表与页面 key 不变，子页面状态不丢
    val state = remember(axis) { TabSlidePagerState(selectedIndex) }
    val layout = remember(state, selectedIndex) { state.moveTo(selectedIndex) }
    LaunchedEffect(layout) {
        if (layout.transition.startOffsets != layout.transition.targetOffsets) {
            layout.progress.animateTo(1f, tween(TAB_SLIDE_DURATION_MS))
        }
    }
    // 选中页必须在当帧挂载：即使调用方的已访问集合更新慢一拍，也不会出现空白帧
    val pageIndices =
        if (selectedIndex in mountedIndices) {
            mountedIndices
        } else {
            mountedIndices + selectedIndex
        }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(modifier = modifier.clipToBounds()) {
        pageIndices.forEach { index ->
            key(index) {
                val active = index == selectedIndex
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .zIndex(if (active) 1f else 0f)
                            .graphicsLayer {
                                val offset =
                                    layout.transition.offsetAt(index) { layout.progress.value }
                                        ?: if (index < selectedIndex) {
                                            -TAB_SLIDE_HIDDEN_OFFSET
                                        } else {
                                            TAB_SLIDE_HIDDEN_OFFSET
                                        }
                                translationX = tabSlideTranslationX(offset, size.width, isRtl, axis)
                                translationY = tabSlideTranslationY(offset, size.height, axis)
                            }.then(if (active) Modifier else Modifier.tabSlideInactiveInteraction()),
                ) {
                    content(index)
                }
            }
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
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val widthPx =
        with(density) {
            LocalConfiguration.current.screenWidthDp.dp
                .toPx()
        }
    var previousKey by remember { mutableIntStateOf(tabKey) }
    val offset = remember { Animatable(0f) }
    LaunchedEffect(tabKey) {
        if (tabKey != previousKey) {
            // 下标变大视为前进，RTL 下由共享偏移函数镜像到另一侧
            val direction = slideDirection(previousKey, tabKey)
            previousKey = tabKey
            offset.snapTo(slideOffsetPx(widthPx, direction, isRtl, entering = true))
            offset.animateTo(0f, pageEnterTween())
        }
    }
    return offset
}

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
            alpha.animateTo(1f, pageEnterTween())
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
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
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
            val direction = slideDirection(previousKey, tabKey)
            previousKey = tabKey
            slideX.snapTo(slideOffsetPx(widthPx, direction, isRtl, entering = true))
            alpha.snapTo(0.2f)
            launch {
                slideX.animateTo(0f, pageEnterTween())
            }
            alpha.animateTo(1f, pageEnterTween())
        }
    }
    return TabTransitionState(slideX, alpha)
}
