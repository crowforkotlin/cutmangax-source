package com.crow.mangax.tools.extensions

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Density
import androidx.recyclerview.widget.RecyclerView

/** 使用实际容器宽度计算列数，补回网格两侧边距后复用统一策略。 */
internal data class MangaXGrid(
    val preferredColumns: Int,
    val textScale: Float,
    val windowWidth: Float,
    val grid: Boolean,
) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(
        availableSize: Int,
        spacing: Int,
    ): List<Int> {
        val fullWidth = availableSize.coerceAtLeast(0).toDp().value + 2 * POSTER_GRID_HORIZONTAL_PADDING_DP
        val count =
            if (grid) {
                resolvePosterGridColumns(fullWidth, textScale, preferredColumns, windowWidth)
            } else {
                resolveWorkListColumns(fullWidth, textScale, windowWidth)
            }
        val cellsWidth = (availableSize - spacing.coerceAtLeast(0) * (count - 1)).coerceAtLeast(0)
        val baseWidth = cellsWidth / count
        val extra = cellsWidth % count
        return List(count) { index -> baseWidth + if (index < extra) 1 else 0 }
    }
}

/**
 * 给 RecyclerView 的每个条目套用字号倍率。
 *
 * 不能只对 RecyclerView 根视图缩放：条目视图是回收复用的，绑定时机在布局之后，
 * 根视图缩放管不到它们。这里挂子视图附着监听，每次条目进入窗口时套用一次，
 * [MangaXUiScale.apply] 内部用 tag 记录原始字号，重复调用不会越放越大。
 */
fun MangaXUiScale.attachToRecyclerView(
    recyclerView: RecyclerView,
    scale: Float,
) {
    if (scale == 1f) return
    recyclerView.addOnChildAttachStateChangeListener(
        object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: android.view.View) {
                apply(view, scale)
            }

            override fun onChildViewDetachedFromWindow(view: android.view.View) = Unit
        },
    )
}
