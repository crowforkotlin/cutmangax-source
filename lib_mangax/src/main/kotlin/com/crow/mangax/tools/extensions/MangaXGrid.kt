package com.crow.mangax.tools.extensions

import android.content.Context
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.windowSizeClass
import com.crow.mangax.model.MangaXPreferencesConfig
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 漫画列表的列数。
 *
 * 用户可选「自适应」或固定 2~6 列。自适应按当前窗口宽度算：每列至少 [MIN_ITEM_WIDTH_DP]，
 * 屏幕越宽列越多，避免平板上卡片被拉成巨幅、手机上又挤成一条缝。
 *
 * 上限跟着 [com.crow.base.tools.extensions.WindowSizeClass] 放宽：窗口到 expanded（840dp）
 * 允许 7 列、extraLarge（1600dp）允许 8 列，否则大平板上 6 列会把卡片拉得很宽。
 */
object MangaXGrid {
    /** 单张卡片的最小可读宽度，低于这个值标题会被裁掉 */
    private const val MIN_ITEM_WIDTH_DP = 108f

    fun resolveColumns(context: Context): Int {
        val fixed = MangaXPreferencesConfig.mGridColumns
        if (fixed > 0) return fixed.coerceIn(2, 6)

        val sizeClass = context.windowSizeClass()
        val columns = (sizeClass.widthDp / MIN_ITEM_WIDTH_DP).toInt()
        val maxColumns =
            when {
                sizeClass.isWidthAtLeastExtraLarge -> 8
                sizeClass.isWidthAtLeastExpanded -> 7
                else -> 6
            }
        return columns.coerceIn(2, maxColumns)
    }

    /**
     * 卡片网格的列策略（Compose 版）。
     *
     * 原来按「窗口宽度 / 固定最小宽」算列数再交给 [GridCells.Fixed]，横屏时宽度很大、
     * 列数被封顶，卡片就被拉成巨幅；竖屏又因为算出来的列数偏多而挤成一条缝。
     * 这里改成按封面宽度分档的一套：
     * 用 [GridCells.Adaptive] 给定最小单元格宽度，让框架自己决定列数，卡片宽度永远落在
     * 最小宽度附近；并且**横屏（高度紧凑）压到 100dp**，一行放更多，避免巨卡。
     *
     * 用户显式设置的固定列数仍然优先。

     * 按 [android.content.res.Configuration] 算列策略。
     *
     * 与 Context 版本的区别：Configuration 是 Compose 的状态（`LocalConfiguration`），
     * 旋转 / 分屏 / 折叠屏展开时会触发重组并重新算列；用 `LocalContext.current` 时
     * Context 实例不变，页面不会重组，网格会停留在旋转前的列数
     * （表现就是「横屏后还是一片小封面，切个标签才恢复」）。
     */
    fun resolveCells(configuration: android.content.res.Configuration): GridCells {
        val fixed = MangaXPreferencesConfig.mGridColumns
        if (fixed > 0) return GridCells.Fixed(fixed.coerceIn(2, 6))
        return GridCells.Adaptive(resolveCellMinSizeDp(configuration).dp)
    }

    /** 按 Configuration 取网格最小单元格宽度，档位与 [resolveCellMinSizeDp] 相同 */
    fun resolveCellMinSizeDp(configuration: android.content.res.Configuration): Int {
        val sizeClass = configuration.windowSizeClass()
        return when {
            sizeClass.isWidthCompact || sizeClass.isHeightCompact -> 100
            sizeClass.isWidthAtLeastLarge -> 180
            sizeClass.isWidthAtLeastExpanded -> 150
            sizeClass.isWidthAtLeastMedium -> 128
            else -> 100
        }
    }

    fun resolveCells(context: Context): GridCells {
        val fixed = MangaXPreferencesConfig.mGridColumns
        if (fixed > 0) return GridCells.Fixed(fixed.coerceIn(2, 6))
        return GridCells.Adaptive(resolveCellMinSizeDp(context).dp)
    }

    /** 网格最小单元格宽度（dp），档位与封面网格保持一致 */
    fun resolveCellMinSizeDp(context: Context): Int {
        val sizeClass = context.windowSizeClass()
        return when {
            // 横屏手机、分屏：高度紧凑，格子再大就只剩两三列
            sizeClass.isWidthCompact || sizeClass.isHeightCompact -> 100
            sizeClass.isWidthAtLeastLarge -> 180
            sizeClass.isWidthAtLeastExpanded -> 150
            sizeClass.isWidthAtLeastMedium -> 128
            else -> 100
        }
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
