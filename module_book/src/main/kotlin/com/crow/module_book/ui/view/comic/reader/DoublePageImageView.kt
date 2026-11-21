package com.crow.module_book.ui.view.comic.reader

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.min

/**
 * 双列模式下「一面」的绘制。
 *
 * 为什么不用两个 `SubsamplingScaleImageView` 并排：那样两页之间必然出现一条缝。
 * 每个 View 的尺寸只能是整数像素，而图片按等比缩放绘制，两者差最多 1px，
 * 那 1px 就露出底色；把缩放类型改成 FILL/CROP 也只是把误差挪到边缘，仍有半像素缝。
 * 这里改成**一个 View 一次 onDraw 画两张图**，接缝在同一个画布里，从根上不存在。
 *
 * 缩放也归这一个 View 管：双指捏合与双击共用同一套 scale/translate，
 * 两页永远同步移动，不会出现"只放大了其中一页"。
 *
 * 触摸策略：未放大时不消费事件（交给 RecyclerView 翻页），放大后才接管做平移。
 */
class DoublePageImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val MAX_SCALE = 3f
        private const val DOUBLE_TAP_SCALE = 2f
        private const val ANIM_DURATION = 200L
    }

    private val mBitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val mDst = RectF()

    private var mLeft: Bitmap? = null
    private var mRight: Bitmap? = null

    private var mScale = 1f
    private var mTransX = 0f
    private var mTransY = 0f
    private var mAnimator: ValueAnimator? = null

    /** 两张图各自的绘制矩形，onDraw 里算一次，供绘制与边界限制共用。 */
    private val mLeftDst = RectF()
    private val mRightDst = RectF()

    private val mScaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val target = (mScale * detector.scaleFactor).coerceIn(1f, MAX_SCALE)
                // 以捏合焦点为锚点缩放：onDraw 用的是"先平移再缩放"（原点缩放），
                // 屏幕坐标 = 内容坐标 * scale + trans，要让焦点下的内容不动，
                // 就有 trans' = focus - (focus - trans) * (scale'/scale)。
                // 之前套的是"绕视图中心缩放"的公式，所以放大时画面会往中心飘。
                val focusX = detector.focusX
                val focusY = detector.focusY
                val ratio = target / mScale
                mTransX = focusX - (focusX - mTransX) * ratio
                mTransY = focusY - (focusY - mTransY) * ratio
                mScale = target
                if (mScale <= 1f) {
                    mTransX = 0f
                    mTransY = 0f
                }
                clampTranslation()
                invalidate()
                return true
            }
        },
    )

    private val mTapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {

            override fun onDown(e: MotionEvent): Boolean = true

            override fun onDoubleTap(e: MotionEvent): Boolean {
                animateTo(if (mScale > 1f) 1f else DOUBLE_TAP_SCALE, e.x, e.y)
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float,
            ): Boolean {
                if (mScale <= 1f) return false
                mTransX -= distanceX
                mTransY -= distanceY
                clampTranslation()
                invalidate()
                return true
            }
        },
    )

    /**
     * 设置这一面要画的两张图。
     *
     * 传 null 表示那一侧没有页（首页单独显示、或末页只剩一页），对应半边留底色。
     */
    fun setBitmaps(left: Bitmap?, right: Bitmap?) {
        mLeft = left
        mRight = right
        resetZoom()
        invalidate()
    }

    fun resetZoom() {
        mAnimator?.cancel()
        mAnimator = null
        mScale = 1f
        mTransX = 0f
        mTransY = 0f
    }

    override fun onDetachedFromWindow() {
        mAnimator?.cancel()
        mAnimator = null
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        mScaleDetector.onTouchEvent(ev)
        mTapDetector.onTouchEvent(ev)
        if (mScale > 1f) {
            // 放大期间独占手势，否则 RecyclerView 会把横向滑动抢走去做翻页
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        return super.dispatchTouchEvent(ev)
    }

    /**
     * 必须消费 DOWN，否则收不到后续事件。
     *
     * 普通 View 的 `onTouchEvent` 默认返回 false（不可点击），DOWN 一旦返回 false，
     * 系统就不会再把 MOVE/UP 与第二根手指送过来——双击的第二下、双指捏合全部失效，
     * 表现就是"怎么都不放大"。这里返回 true 只是"我要继续收事件"，父级
     * RecyclerView 仍可在横向拖动时用 `onInterceptTouchEvent` 抢走事件去翻页。
     *
     * 两指以上时主动禁止父级拦截，避免捏合被当成横向拖动抢走。
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount >= 2) parent?.requestDisallowInterceptTouchEvent(true)
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            if (mScale <= 1f) parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    private fun animateTo(target: Float, focusX: Float, focusY: Float) {
        mAnimator?.cancel()
        val from = mScale
        val startTransX = mTransX
        val startTransY = mTransY
        mAnimator = ValueAnimator.ofFloat(from, target).apply {
            duration = ANIM_DURATION
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val value = it.animatedValue as Float
                if (value <= 1f) {
                    mScale = 1f
                    mTransX = 0f
                    mTransY = 0f
                } else {
                    // 与双指缩放同一套锚点公式：从起始位移线性过渡到目标比例，
                    // 保证双击点下的内容在动画过程中始终不动
                    val ratio = value / from
                    mScale = value
                    mTransX = focusX - (focusX - startTransX) * ratio
                    mTransY = focusY - (focusY - startTransY) * ratio
                }
                clampTranslation()
                invalidate()
            }
            start()
        }
    }

    private fun clampTranslation() {
        if (mScale <= 1f) {
            mTransX = 0f
            mTransY = 0f
            return
        }
        // 原点缩放下内容占 [0, w*s] + trans，要盖满视图就得让 trans ∈ [w(1-s), 0]
        val maxX = width * (mScale - 1f)
        val maxY = height * (mScale - 1f)
        mTransX = mTransX.coerceIn(-maxX, 0f)
        mTransY = mTransY.coerceIn(-maxY, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = mLeft
        val right = mRight
        if (left == null && right == null) return

        layoutSlots(left, right)

        canvas.save()
        // 先平移再缩放（等价"绕原点缩放"）：缩放锚点公式与边界限制都按这个约定写
        canvas.translate(mTransX, mTransY)
        canvas.scale(mScale, mScale)

        if (left != null && !mLeftDst.isEmpty) {
            mDst.set(mLeftDst)
            canvas.drawBitmap(left, null, mDst, mBitmapPaint)
        }
        if (right != null && !mRightDst.isEmpty) {
            mDst.set(mRightDst)
            canvas.drawBitmap(right, null, mDst, mBitmapPaint)
        }
        canvas.restore()
    }

    /**
     * 算两张图的落位。
     *
     * 规则：两页都按「半屏宽 × 屏高」等比缩放，高度不同则各自垂直居中；
     * 两张的宽度相加就是整行宽度，整行水平居中。所以两页是**紧贴**的，
     * 只有一页时那一页自己占满宽度居中。
     */
    private fun layoutSlots(left: Bitmap?, right: Bitmap?) {
        val availableWidth = width.toFloat()
        val availableHeight = height.toFloat()
        if (availableWidth <= 0f || availableHeight <= 0f) return

        mLeftDst.setEmpty()
        mRightDst.setEmpty()

        when {
            left != null && right != null -> {
                val boxWidth = availableWidth / 2f
                val leftScale = min(boxWidth / left.width, availableHeight / left.height)
                val rightScale = min(boxWidth / right.width, availableHeight / right.height)
                val leftWidth = left.width * leftScale
                val leftHeight = left.height * leftScale
                val rightWidth = right.width * rightScale
                val rightHeight = right.height * rightScale
                val startX = (availableWidth - leftWidth - rightWidth) / 2f
                mLeftDst.set(
                    startX,
                    (availableHeight - leftHeight) / 2f,
                    startX + leftWidth,
                    (availableHeight + leftHeight) / 2f,
                )
                // 左图右边缘多铺 1px，压到右图下面：两张图各自做双线性过滤，
                // 边缘像素会和"透明"混合，紧挨着画就会出现一条暗缝。重叠 1px 由
                // 后画的右图盖住，缝就没了（1px 相对整页宽度的形变肉眼不可见）。
                mRightDst.set(
                    startX + leftWidth,
                    (availableHeight - rightHeight) / 2f,
                    startX + leftWidth + rightWidth,
                    (availableHeight + rightHeight) / 2f,
                )
                mLeftDst.right += 1f
            }
            left != null -> layoutSingle(left, mLeftDst)
            right != null -> layoutSingle(right, mRightDst)
        }
    }

    private fun layoutSingle(bitmap: Bitmap, dst: RectF) {
        val availableWidth = width.toFloat()
        val availableHeight = height.toFloat()
        val scale = min(availableWidth / bitmap.width, availableHeight / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val startX = (availableWidth - drawWidth) / 2f
        val startY = (availableHeight - drawHeight) / 2f
        dst.set(startX, startY, startX + drawWidth, startY + drawHeight)
    }
}