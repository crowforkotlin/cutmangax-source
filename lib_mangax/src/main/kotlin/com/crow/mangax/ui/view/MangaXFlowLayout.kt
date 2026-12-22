package com.crow.mangax.ui.view

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/**
 * 自动换行、整体居中的流式布局。
 *
 * 调色板用它而不是 GridLayout：色块数量变化时（预设 + 自定义入口）
 * GridLayout 的固定列数会溢出屏幕，或者留下大片空白。
 * 这里按子视图实际宽度逐行排布，每行居中，屏幕宽窄都能自适应。
 */
class MangaXFlowLayout
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : ViewGroup(context, attrs, defStyleAttr) {
        private val horizontalGap = (6 * resources.displayMetrics.density).toInt()
        private val verticalGap = (6 * resources.displayMetrics.density).toInt()

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            var rowWidth = 0
            var rowHeight = 0
            var totalHeight = 0
            var maxRowWidth = 0
            var rows = 0

            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.visibility == GONE) continue
                measureChild(child, widthMeasureSpec, heightMeasureSpec)
                val w = child.measuredWidth
                val h = child.measuredHeight

                if (rowWidth > 0 && rowWidth + horizontalGap + w > available) {
                    maxRowWidth = maxOf(maxRowWidth, rowWidth)
                    totalHeight += rowHeight + verticalGap
                    rows++
                    rowWidth = w
                    rowHeight = h
                } else {
                    rowWidth = if (rowWidth == 0) w else rowWidth + horizontalGap + w
                    rowHeight = maxOf(rowHeight, h)
                }
            }
            maxRowWidth = maxOf(maxRowWidth, rowWidth)
            totalHeight += rowHeight

            setMeasuredDimension(
                resolveSize(maxRowWidth + paddingLeft + paddingRight, widthMeasureSpec),
                resolveSize(totalHeight + paddingTop + paddingBottom, heightMeasureSpec),
            )
        }

        override fun onLayout(
            changed: Boolean,
            l: Int,
            t: Int,
            r: Int,
            b: Int,
        ) {
            val available = r - l - paddingLeft - paddingRight
            var y = paddingTop
            var rowStart = 0
            var rowWidth = 0
            var rowHeight = 0

            fun layoutRow(
                startIndex: Int,
                endIndex: Int,
                rowW: Int,
                rowH: Int,
                top: Int,
            ) {
                var x = paddingLeft + (available - rowW) / 2
                for (i in startIndex until endIndex) {
                    val child = getChildAt(i)
                    if (child.visibility == GONE) continue
                    child.layout(x, top, x + child.measuredWidth, top + child.measuredHeight)
                    x += child.measuredWidth + horizontalGap
                }
            }

            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.visibility == GONE) continue
                val w = child.measuredWidth
                val h = child.measuredHeight

                if (rowWidth > 0 && rowWidth + horizontalGap + w > available) {
                    layoutRow(rowStart, i, rowWidth, rowHeight, y)
                    y += rowHeight + verticalGap
                    rowStart = i
                    rowWidth = w
                    rowHeight = h
                } else {
                    rowWidth = if (rowWidth == 0) w else rowWidth + horizontalGap + w
                    rowHeight = maxOf(rowHeight, h)
                }
            }
            if (rowStart < childCount) {
                layoutRow(rowStart, childCount, rowWidth, rowHeight, y)
            }
        }
    }
