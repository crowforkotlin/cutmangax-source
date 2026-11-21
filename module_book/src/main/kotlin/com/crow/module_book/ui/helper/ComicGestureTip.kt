package com.crow.module_book.ui.helper

import android.view.GestureDetector
import android.view.MotionEvent
import androidx.lifecycle.lifecycleScope
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 漫画类别
 *
 * 2023-11-05 02:25:40 周日 上午
 * @author crowforkotlin
 */
class ComicGestureTip(private val mActivity: ComicActivity, private val listener: GestureHelper.GestureListener) : GestureDetector.SimpleOnGestureListener() {

    companion object {

        private val _mCurrentGravityFlow = MutableSharedFlow<Int>(replay = 0)
        val mCurrentGravityFlow: SharedFlow<Int> get() = _mCurrentGravityFlow

        const val TOP = 0
        const val CENTER = 1
        const val BOTTOM = 2
        const val LEFT = 4
        const val RIGHT = 5
    }

    private var mInitialTouchX = 0f
    private var mInitialTouchY = 0f
    private var mSkip: Boolean = false
    private var mIsDispatching = false
    private var mAverageHeight = 0
    private var mWidth = 0
    private var mHeight = 0

    /**
     * 中区左右边界（像素）。
     *
     * 旧实现是"屏幕三等分"（`measuredWidth / 3`）。设置里开放了中区宽度百分比后，
     * 边界改由 [ReaderSetting.mAreaRatio] 决定；取默认值 33 时算出来的结果与三等分
     * 只差整数取整的 1px，所以没调过这项的用户行为不变。
     */
    private var mCenterLeft = 0
    private var mCenterRight = 0
    private val mGestureDetector = GestureDetector(mActivity, this)

    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        if (mSkip) return super.onSingleTapConfirmed(e)
        else {
            val x = e.x
            val y = e.y
            val gravity = when(ComicCategories.CURRENT_AREA) {
                ComicCategories.CLOSE -> {
                    listener.onTouch(CENTER, e)
                    return super.onSingleTapConfirmed(e)
                }
                ComicCategories.AREA_ADAPTIVE -> {
                    when (ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_STANDARD,
                        ComicCategories.READER_MODE_STRIPT,
                        ComicCategories.READER_MODE_PAGE_VERTICAL_TTB -> {
                            doLShape(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> {
                            doLShapeReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR -> {
                            doLeftOrRight(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL,
                        -> {
                            doLeftOrRightReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR -> {
                            doLeftOrRight(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        else -> {
                            listener.onTouch(CENTER, e)
                            return super.onSingleTapConfirmed(e)
                        }
                    }
                }
                ComicCategories.AREA_LEFT_RIGHT -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL -> {
                            doLeftOrRightReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        else -> {
                            doLeftOrRight(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                    }
                }
                ComicCategories.AREA_L_SHAPE -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> {
                            doLShapeReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL -> {
                            doLShapeHorizontal(x, y, e, true) { return super.onSingleTapConfirmed(e) }
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR -> {
                            doLShapeHorizontal(x, y, e, false) { return super.onSingleTapConfirmed(e) }
                        }
                        else -> {
                            doLShape(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                    }
                }
                else -> {
                    listener.onTouch(CENTER, e)
                    return super.onSingleTapConfirmed(e)
                }
            }
            mActivity.lifecycleScope.launch { _mCurrentGravityFlow.emit(gravity) }
        }
        return super.onSingleTapConfirmed(e)
    }

    /**
     * 横向阅读用的 L 型分区：把纵向版的上下带子换成左右带子。
     *
     * 纵向 L（[doLShape]）：上 1/3 整条 = 上一页、下 1/3 整条 = 下一页、中间 1/3 再按
     * 左/中/右分。横向翻页时手指是左右移动的，所以整体转 90°：左 1/3 整条 = 上一页、
     * 右 1/3 整条 = 下一页、中间 1/3 再按上/中/下分。
     *
     * [reverse] 为真时左右两侧的角色对调（从右到左阅读）。
     */
    private inline fun doLShapeHorizontal(x: Float, y: Float, e: MotionEvent, reverse: Boolean, block: () -> Int): Int {
        val rowHeight = mAverageHeight
        return when {
            x < mCenterLeft -> if (reverse) RIGHT else LEFT
            x < mCenterRight -> when {
                y < rowHeight -> TOP
                y < rowHeight shl 1 -> {
                    listener.onTouch(CENTER, e)
                    block()
                }
                else -> BOTTOM
            }
            else -> if (reverse) LEFT else RIGHT
        }
    }
    private inline fun doLeftOrRight(x: Float, y: Float, e: MotionEvent, block: () -> Int): Int {
        return if (x < mCenterLeft) {
            LEFT
        } else if (x < mCenterRight) {
            listener.onTouch(CENTER, e)
            block()
        } else {
            RIGHT
        }
    }
    private inline fun doLeftOrRightReverse(x: Float, y: Float, e: MotionEvent, block: () -> Int): Int {
        return if (x < mCenterLeft) {
            RIGHT
        } else if (x < mCenterRight) {
            listener.onTouch(CENTER, e)
            block()
        } else {
            LEFT
        }
    }
    private inline fun doLShape(x: Float, y: Float, e: MotionEvent, block: () -> Int) : Int {
        return if (y < mAverageHeight) {
            TOP
        } else if (y < mAverageHeight shl 1) {
            if (x < mCenterLeft) {
                TOP
            } else if (x < mCenterRight) {
                listener.onTouch(CENTER, e)
                block()
            } else {
                BOTTOM
            }
        } else {
            BOTTOM
        }
    }
    private inline fun doLShapeReverse(x: Float, y: Float, e: MotionEvent, block: () -> Int) : Int {
        return if (y < mAverageHeight) {
            BOTTOM
        } else if (y < mAverageHeight shl 1) {
            if (x < mCenterLeft) {
                BOTTOM
            } else if (x < mCenterRight) {
                listener.onTouch(CENTER, e)
                block()
            } else {
                TOP
            }
        } else {
            TOP
        }
    }


    fun dispatchTouchEvent(ev: MotionEvent, measuredWidth: Int, measuredHeight: Int): Boolean {
        mWidth = measuredWidth
        mHeight = measuredHeight
        // 边界统一由 ReaderAreaBounds 算，示意图层用同一套，避免两边不一致
        mCenterLeft = ReaderAreaBounds.centerLeft(measuredWidth)
        mCenterRight = ReaderAreaBounds.centerRight(measuredWidth)
        // 高度不开放设置：横竖两种 L 型区域仍按三等分
        mAverageHeight = ReaderAreaBounds.rowHeight(measuredHeight)
        val x = ev.x
        val y = ev.y
        when(ev.action) {
            MotionEvent.ACTION_DOWN -> {
                mSkip = false
                mInitialTouchX = x
                mInitialTouchY = y
            }
            MotionEvent.ACTION_MOVE -> {
                val deltaX = x - mInitialTouchX
                val deltaY = y - mInitialTouchY
                if (abs(deltaX) > 0.1 || abs(deltaY) > 0.1) { mSkip = true }
            }
        }
        mGestureDetector.onTouchEvent(ev)
        return false
    }
}