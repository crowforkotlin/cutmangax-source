package com.crow.mangax.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * 色相圆盘。
 *
 * 角度决定色相，半径决定饱和度——与常见取色器一致：
 * 中心是白色（无饱和），外圈是最饱和的纯色。
 * 触摸拖动时回调 [onColorChanged]，由调用方决定如何展示与保存。
 */
class MangaXColorWheelView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : View(context, attrs, defStyleAttr) {
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val markerPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f * resources.displayMetrics.density
                color = Color.WHITE
            }
        private val markerShadow =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 5f * resources.displayMetrics.density
                color = Color.parseColor("#66000000")
            }
        private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        /** 当前色相 0~360 */
        var hue: Float = 0f
            private set

        /** 当前饱和度 0~1 */
        var saturation: Float = 0.7f
            private set

        var onColorChanged: ((hue: Float, saturation: Float) -> Unit)? = null

        private var sweep: SweepGradient? = null

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            sweep =
                SweepGradient(
                    w / 2f,
                    h / 2f,
                    intArrayOf(
                        Color.RED,
                        Color.MAGENTA,
                        Color.BLUE,
                        Color.CYAN,
                        Color.GREEN,
                        Color.YELLOW,
                        Color.RED,
                    ),
                    null,
                )
        }

        fun setColor(
            h: Float,
            s: Float,
        ) {
            hue = ((h % 360f) + 360f) % 360f
            saturation = s.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width, height) / 2f - 6f * resources.displayMetrics.density

            // 色相环
            ringPaint.shader = sweep
            canvas.drawCircle(cx, cy, radius, ringPaint)
            ringPaint.shader = null

            // 中心白色 → 透明，表现饱和度从外到内的衰减
            whitePaint.alpha = 255
            canvas.drawCircle(cx, cy, radius * (1f - saturation), whitePaint)

            // 当前位置标记
            val angle = Math.toRadians(hue.toDouble())
            val r = radius * saturation
            val mx = cx + (r * Math.cos(angle)).toFloat()
            val my = cy + (r * Math.sin(angle)).toFloat()
            canvas.drawCircle(mx, my, 9f * resources.displayMetrics.density, markerShadow)
            canvas.drawCircle(mx, my, 9f * resources.displayMetrics.density, markerPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val cx = width / 2f
                    val cy = height / 2f
                    val radius = min(width, height) / 2f - 6f * resources.displayMetrics.density
                    val dx = event.x - cx
                    val dy = event.y - cy
                    val dist = hypot(dx, dy)
                    // 角度 → 色相；半径 → 饱和度
                    val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    hue = ((deg % 360f) + 360f) % 360f
                    saturation = (dist / radius).coerceIn(0f, 1f)
                    invalidate()
                    onColorChanged?.invoke(hue, saturation)
                    return true
                }
            }
            return true
        }

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            val size = (220 * resources.displayMetrics.density).toInt()
            setMeasuredDimension(
                resolveSize(size, widthMeasureSpec),
                resolveSize(size, heightMeasureSpec),
            )
        }
    }
