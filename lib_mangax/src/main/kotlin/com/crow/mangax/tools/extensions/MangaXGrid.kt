package com.crow.mangax.tools.extensions

import android.content.Context
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.model.MangaXPreferencesConfig

/**
 * 漫画列表的列数。
 *
 * 用户可选"自适应"或固定 2~6 列。自适应按屏幕宽度算：每列至少 [MIN_ITEM_WIDTH_DP]，
 * 屏幕越宽列越多，避免平板上卡片被拉成巨幅、手机上又挤成一条缝。
 */
object MangaXGrid {

    /** 单张卡片的最小可读宽度，低于这个值标题会被裁掉 */
    private const val MIN_ITEM_WIDTH_DP = 108f

    fun resolveColumns(context: Context): Int {
        val fixed = MangaXPreferencesConfig.mGridColumns
        if (fixed > 0) return fixed.coerceIn(2, 6)

        val widthDp = context.resources.configuration.screenWidthDp.toFloat()
        return (widthDp / MIN_ITEM_WIDTH_DP).toInt().coerceIn(2, 6)
    }
}

/**
 * 给 RecyclerView 的每个条目套用字号倍率。
 *
 * 不能只对 RecyclerView 根视图缩放：条目视图是回收复用的，绑定时机在布局之后，
 * 根视图缩放管不到它们。这里挂子视图附着监听，每次条目进入窗口时套用一次，
 * [MangaXUiScale.apply] 内部用 tag 记录原始字号，重复调用不会越放越大。
 */
fun MangaXUiScale.attachToRecyclerView(recyclerView: RecyclerView, scale: Float) {
    if (scale == 1f) return
    recyclerView.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
        override fun onChildViewAttachedToWindow(view: android.view.View) {
            apply(view, scale)
        }

        override fun onChildViewDetachedFromWindow(view: android.view.View) = Unit
    })
}
