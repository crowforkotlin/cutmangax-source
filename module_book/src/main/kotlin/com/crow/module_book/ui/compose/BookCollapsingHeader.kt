package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * 详情页窄屏的吸附块：按钮行常驻，标签行随滚动连续折叠 / 展开。
 *
 * 为什么是「折叠」而不是「两行分别钉住」：Compose 的 `stickyHeader` 只支持单层吸顶，
 * 下一个吸顶项到达时会把上一个顶出去，做不到「按钮钉住、标签再叠在它下面」同时存在。
 * 曾用「上层叠加 + 逐帧偏移」模拟，实机上吸附位置会错位，所以这里用框架内最稳的形态：
 * 一个吸顶块里放两行 —— 向下滚动时标签行高度跟手缩到 0（只剩按钮钉住），
 * 向上滚动时再连续展开，手感与旧版 AppBarLayout 的 `scroll|enterAlways` 一致。
 */

/** 折叠状态：0 = 标签行完全展开，1 = 完全收起。 */
@Stable
class BookCollapseState {
    var collapsed by mutableFloatStateOf(0f)

    /** 标签行完全展开时的高度（像素）；还没测量到时为 0，此时不做折叠。 */
    internal var tabHeightPx by mutableIntStateOf(0)
}

@Composable
fun rememberBookCollapseState(): BookCollapseState = remember { BookCollapseState() }

/**
 * 挂到列表上的嵌套滚动：先收放标签行，剩下的增量才交给列表。
 *
 * 折叠量由滚动增量驱动而不是时间动画：手指停在哪，标签就露多少，跟手、不回跳。
 * 走嵌套滚动还有一点好处：折叠时列表的滚动位置不会因为布局变矮而漂移。
 */
@Composable
fun collapseScrollModifier(state: BookCollapseState): Modifier {
    val connection = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val height = state.tabHeightPx
                if (height <= 0) return Offset.Zero
                val dy = available.y
                // 手指上滑（dy < 0）→ collapsed 增大；下滑 → 减小；一次只走完剩下的行程
                val next = (state.collapsed - dy / height).coerceIn(0f, 1f)
                val consumedFraction = next - state.collapsed
                if (consumedFraction == 0f) return Offset.Zero
                state.collapsed = next
                // 消费掉与高度变化等量的滚动量，列表据此少滚这么多像素
                return Offset(0f, -consumedFraction * height)
            }
        }
    }
    return Modifier.nestedScroll(connection)
}

/** 吸附块本体：按钮行 + 可折叠的标签行。 */
@Composable
fun BookCollapsingHeader(
    state: BookCollapseState,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
    tabs: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        action()
        // 用自定义 Layout 量出标签行的完整高度，再按折叠比例决定它实际占多高：
        // 子项始终按完整高度测量（约束放开），只是摆放时被裁掉 —— 这样标签行不会先被压扁再消失
        Layout(
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { state.tabHeightPx = it.size.height },
                ) {
                    tabs()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { measurables, constraints ->
            val placeable = measurables.first().measure(
                constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
            )
            val full = placeable.height
            val visible = (full * (1f - state.collapsed)).roundToInt().coerceIn(0, full)
            layout(constraints.maxWidth, visible) { placeable.place(0, 0) }
        }
    }
}
