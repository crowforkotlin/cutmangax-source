package com.crow.module_book.ui.view.comic.reader

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout

/**
 * 双列模式的一面：把「两页」当成一个整体来缩放。
 *
 * 为什么不用每页各自的 `SubsamplingScaleImageView` 缩放：双击时只放大其中一页，
 * 两页会一高一低、位置错开，读起来是坏的。这里把整行（两页）当子 View 整体做
 * `scaleX/scaleY` 与平移，双击放大 2 倍、再双击复原，与 JHenTai 的
 * `PhotoViewGalleryPageOptions.customChild` 行为一致。
 *
 * 未放大时**不消费触摸**：直接交给子 View 与 RecyclerView，翻页与点击区域判定保持原样。
 * 放大后才接管事件做平移，避免放大状态下误翻页。
 */
class DoublePageFrame @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    companion object {
        private const val MAX_SCALE = 2.5f
        private const val DOUBLE_TAP_SCALE = 2f
        private const val ANIM_DURATION = 200L
    }

    private val targetChild by lazy(LazyThreadSafetyMode.NONE) { getChildAt(0) }

    private var mScale = 1f
    private var mTransX = 0f
    private var mTransY = 0f
    private var mAnimator: ValueAnimator? = null

    private val mDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {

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
                applyTransform()
                return true
            }
        },
    )

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        mDetector.onTouchEvent(ev)
        // 放大状态自己吃掉事件，做平移；未放大时放行，交给 RecyclerView 翻页
        if (mScale > 1f) {
            // 关键：不请求的话 RecyclerView 会在 MOVE 时把横向滑动抢走去做翻页，
            // 放大后想拖看画面却翻到下一页。放大期间由本 View 独占手势。
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_UP) {
            // 复原后要把拦截权还给 RecyclerView，否则翻页会一直失效
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun animateTo(target: Float, focusX: Float, focusY: Float) {
        mAnimator?.cancel()
        val from = mScale
        mAnimator = ValueAnimator.ofFloat(from, target).apply {
            duration = ANIM_DURATION
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                mScale = it.animatedValue as Float
                if (mScale <= 1f) {
                    // 复原时把位移一并清零，否则下次放大还停在旧位置
                    mTransX = 0f
                    mTransY = 0f
                } else {
                    // 以双击点为中心放大：位移随比例线性收放
                    val span = target - from
                    val ratio = if (span == 0f) 1f else (mScale - from) / span
                    mTransX = (width / 2f - focusX) * (mScale - 1f) * ratio
                    mTransY = (height / 2f - focusY) * (mScale - 1f) * ratio
                }
                applyTransform()
            }
            start()
        }
    }

    private fun applyTransform() {
        targetChild ?: return
        targetChild.scaleX = mScale
        targetChild.scaleY = mScale
        // 限制平移范围：放大后最多露出边界为止
        val maxX = (width * (mScale - 1f)) / 2f
        val maxY = (height * (mScale - 1f)) / 2f
        mTransX = mTransX.coerceIn(-maxX, maxX)
        mTransY = mTransY.coerceIn(-maxY, maxY)
        targetChild.translationX = mTransX
        targetChild.translationY = mTransY
    }

    /** 复原到未缩放状态（列表回收或换页时调用，避免状态串到下一面）。 */
    fun reset() {
        mAnimator?.cancel()
        mAnimator = null
        mScale = 1f
        mTransX = 0f
        mTransY = 0f
        applyTransform()
    }
}
