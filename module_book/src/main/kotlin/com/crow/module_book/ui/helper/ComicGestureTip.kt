package com.crow.module_book.ui.helper

import android.view.GestureDetector
import android.view.MotionEvent
import androidx.lifecycle.lifecycleScope
import com.crow.module_book.ui.activity.ComicActivity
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
    private var mAverageWidth = 0
    private var mAverageHeight = 0
    private var mWidth = 0
    private var mHeight = 0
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
                        -> {
                            doLeftOrRightReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        else -> {
                            listener.onTouch(CENTER, e)
                            return super.onSingleTapConfirmed(e)
                        }
                    }
                }
                ComicCategories.AREA_LEFT_RIGHT -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT, ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL -> {
                            doLeftOrRightReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                        else -> {
                            doLeftOrRight(x, y, e) { return super.onSingleTapConfirmed(e) }
                        }
                    }
                }
                ComicCategories.AREA_L_SHAPE -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT, ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL -> {
                            doLShapeReverse(x, y, e) { return super.onSingleTapConfirmed(e) }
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

    private inline fun doLeftOrRight(x: Float, y: Float, e: MotionEvent, block: () -> Int): Int {
        return if (x < mAverageWidth) {
            LEFT
        } else if (x < mAverageWidth shl 1) {
            listener.onTouch(CENTER, e)
            block()
        } else {
            RIGHT
        }
    }
    private inline fun doLeftOrRightReverse(x: Float, y: Float, e: MotionEvent, block: () -> Int): Int {
        return if (x < mAverageWidth) {
            RIGHT
        } else if (x < mAverageWidth shl 1) {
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
            if (x < mAverageWidth) {
                TOP
            } else if (x < mAverageWidth shl 1) {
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
            if (x < mAverageWidth) {
                BOTTOM
            } else if (x < mAverageWidth shl 1) {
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
        mAverageWidth = measuredWidth / 3
        mAverageHeight = measuredHeight / 3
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