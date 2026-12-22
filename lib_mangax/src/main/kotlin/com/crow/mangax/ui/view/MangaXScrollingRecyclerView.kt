package com.crow.mangax.ui.view

import android.content.Context
import android.util.AttributeSet
import android.util.DisplayMetrics
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.findLastVisibleViewPosition
import com.crow.base.tools.extensions.log

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.base.copymanga.ui.view
 * @Time: 2023/9/9 1:59
 * @Author: CrowForKotlin
 * @Description:
 * @formatter:on
 **************************/
class MangaXScrollingRecyclerView : RecyclerView {
    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    /**
     * 处理滚动RV
     *
     * 2023-09-09 01:16:52 周六 上午
     *
     * @param toPosition 目标位置
     * @param precisePosition 精准的实际位置
     */
    fun onInterceptScrollRv() {
        val itemCount = adapter?.itemCount ?: return
        val lastPosition = findLastVisibleViewPosition()
        val position = if (itemCount <= 60) itemCount shr 1 else itemCount - 60
        scrollToPosition(if (lastPosition >= position) 0 else position)
    }

    fun tryScrollToPosition() {
        post {
            onInterceptScrollRv()
        }
    }

    /**
     * 滚回列表顶部（双击底栏用）。
     *
     * 注意不要复用 [onInterceptScrollRv]：那个是"顶部 ↔ 往下 60 项"的切换，
     * 当前可见位置在切换点之前时会**往下滚**，双击看起来就像"下滑"。
     * 这里固定回到位置 0。
     */
    fun scrollToTop() {
        post {
            scrollToPosition(0)
        }
    }
}
