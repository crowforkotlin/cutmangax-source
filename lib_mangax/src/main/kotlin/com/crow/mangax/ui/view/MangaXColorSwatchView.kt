package com.crow.mangax.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.crow.mangax.R

/**
 * 调色板色块：
 * 圆角卡片底 + 浅色调圆底 + 两个深色块 + 选中时的圆形勾选标记。
 *
 * 另有一种"圆盘"模式（[setWheelIcon]）：画成彩色色相环，
 * 用作"自定义主题色"的入口，一眼就能和预设色块区分开。
 *
 * 纯 Canvas 绘制，不用 Compose：设置页是 XML 布局，
 * 引入 ComposeView 会带来额外的组合开销与主题上下文问题。
 */
class MangaXColorSwatchView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : View(context, attrs, defStyleAttr) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val clipPath = Path()
        private val checkPath = Path()

        private var baseColor: Int = Color.GRAY
        private var selected: Boolean = false
        private var wheelIcon: Boolean = false

        private val density = resources.displayMetrics.density
        private val cardColor = ContextCompat.getColor(context, R.color.mangax_surface_container)
        private val containerColor = ContextCompat.getColor(context, R.color.mangax_primary_container)
        private val onContainerColor = ContextCompat.getColor(context, R.color.mangax_on_primary_container)

        /** 该色块的种子色 */
        fun setSeedColor(color: Int) {
            if (baseColor == color) return
            baseColor = color
            invalidate()
        }

        /** 自定义入口：画成彩色圆盘而不是单色块 */
        fun setWheelIcon(enabled: Boolean) {
            if (wheelIcon == enabled) return
            wheelIcon = enabled
            invalidate()
        }

        fun setSelectedColor(checked: Boolean) {
            if (selected == checked) return
            selected = checked
            invalidate()
        }

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            val size = (SIZE_DP * density).toInt()
            setMeasuredDimension(
                resolveSize(size, widthMeasureSpec),
                resolveSize(size, heightMeasureSpec),
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.40f

            if (wheelIcon) {
                drawWheel(canvas, cx, cy, r)
            } else {
                drawSwatch(canvas, w, h, cx, cy, r)
            }

            if (selected) drawCheck(canvas, cx, cy, r)
        }

        /** 预设色块：浅色圆底 + 左下/右下两个色块 */
        private fun drawSwatch(
            canvas: Canvas,
            w: Float,
            h: Float,
            cx: Float,
            cy: Float,
            r: Float,
        ) {
            paint.color = cardColor
            canvas.drawRoundRect(0f, 0f, w, h, 16f * density, 16f * density, paint)

            paint.color = tone(0.80f)
            canvas.drawCircle(cx, cy, r, paint)

            clipPath.reset()
            clipPath.addCircle(cx, cy, r, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            paint.color = tone(0.90f)
            canvas.drawRect(cx - r, cy, cx, cy + r, paint)
            paint.color = tone(0.60f)
            canvas.drawRect(cx, cy, cx + r, cy + r, paint)
            canvas.restore()
        }

        /** 自定义入口：色相环 + 中心留白 */
        private fun drawWheel(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            r: Float,
        ) {
            val steps = 48
            for (i in 0 until steps) {
                paint.color = Color.HSVToColor(floatArrayOf(i * 360f / steps, 0.85f, 1f))
                canvas.drawArc(
                    cx - r,
                    cy - r,
                    cx + r,
                    cy + r,
                    i * 360f / steps,
                    360f / steps + 0.8f,
                    true,
                    paint,
                )
            }
            paint.color = cardColor
            canvas.drawCircle(cx, cy, r * 0.42f, paint)
        }

        private fun drawCheck(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            r: Float,
        ) {
            val inner = r * 0.56f
            paint.color = containerColor
            canvas.drawCircle(cx, cy, inner, paint)

            paint.color = onContainerColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.2f * density
            paint.strokeCap = Paint.Cap.ROUND
            checkPath.reset()
            checkPath.moveTo(cx - inner * 0.42f, cy)
            checkPath.lineTo(cx - inner * 0.10f, cy + inner * 0.32f)
            checkPath.lineTo(cx + inner * 0.46f, cy - inner * 0.34f)
            canvas.drawPath(checkPath, paint)
            paint.style = Paint.Style.FILL
        }

        /** 同色相、指定明度的颜色（HSL 近似 HCT 的 tone 语义） */
        private fun tone(lightness: Float): Int {
            val hsv = FloatArray(3)
            Color.colorToHSV(baseColor, hsv)
            val sat = hsv[1].coerceIn(0.30f, 0.80f) * 0.72f
            return Color.HSVToColor(floatArrayOf(hsv[0], sat, lightness))
        }

        private companion object {
            const val SIZE_DP = 52f
        }
    }
