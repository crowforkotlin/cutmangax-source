package com.crow.cutmangax.ui.view

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.widget.FrameLayout

/**
 * 把「未指定尺寸」强制成确定尺寸的容器，用来兜住页面根 ComposeView 的测量崩溃。
 *
 * 背景：页面根 ComposeView 会收到 UNSPECIFIED（未指定宽/高）的测量规格，
 * Compose 把它当成「无限」：
 * - 宽无限 → Material3 顶栏按 `constraints.maxWidth` 排版，抛 `Size(2147483647 x …)`；
 * - 高无限 → 页面里的 `verticalScroll` 抛「Vertically scrollable component was measured
 *   with an infinity maximum height constraints」。
 * 这里把未指定（或 0）的宽/高统一换成窗口尺寸（EXACTLY），保证页面拿到有界约束。
 *
 * 日志 tag `CutmangaxWidth` 用来在崩溃报告里回看当时收到的规格。
 */
class MatchWidthFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        Log.w(
            "CutmangaxWidth",
            "MatchWidthFrameLayout.onMeasure widthMode=$widthMode widthSize=$widthSize " +
                "heightMode=$heightMode heightSize=$heightSize",
        )
        val metrics = resources.displayMetrics
        val fixedWidthSpec = if (widthMode == MeasureSpec.UNSPECIFIED || widthSize <= 0) {
            MeasureSpec.makeMeasureSpec(metrics.widthPixels, MeasureSpec.EXACTLY)
        } else {
            widthMeasureSpec
        }
        val fixedHeightSpec = if (heightMode == MeasureSpec.UNSPECIFIED || heightSize <= 0) {
            MeasureSpec.makeMeasureSpec(metrics.heightPixels, MeasureSpec.EXACTLY)
        } else {
            heightMeasureSpec
        }
        super.onMeasure(fixedWidthSpec, fixedHeightSpec)
    }
}
