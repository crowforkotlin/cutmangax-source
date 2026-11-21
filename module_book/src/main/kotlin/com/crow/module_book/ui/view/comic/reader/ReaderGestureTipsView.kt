package com.crow.module_book.ui.view.comic.reader

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Paint.FontMetrics
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.crow.mangax.font.MangaXFontProvider
import com.crow.module_book.R
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.module_book.ui.helper.ReaderAreaBounds

/**
 * ● GestureTipsView
 *
 * ● 2024/6/15 22:11
 * @author crowforkotlin
 * @formatter:on
 */
class ReaderGestureTipsView : View {

    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int = 0) : super(context, attrs, defStyleAttr)

    private val mPathPaint = Paint()
    private val mLinePaint = Paint()
    private val mTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mGreen = Color.parseColor("#6651CF66")
    private val mRed = Color.parseColor("#66ff6b6b")
    private val mBlue = Color.parseColor("#66339af0")
    private val mBlack = Color.parseColor("#8C000000")
    private val mWhite = Color.parseColor("#8CFFFFFF")
    private val mRect = Rect()
    private val mPath = Path()
    private val mOptionString = context.getString(R.string.book_reader)
    private val mPrevString = context.getString(R.string.book_prev_page)
    private val mNextString = context.getString(R.string.book_next_page)

    init {
        val dp3 = resources.getDimension(com.crow.base.R.dimen.base_dp3)
        mLinePaint.strokeWidth = dp3
        mLinePaint.color = Color.WHITE
        mLinePaint.isAntiAlias = true
        mTextPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(com.crow.base.R.dimen.base_sp24), resources.displayMetrics)
        mTextPaint.strokeWidth = resources.getDimension(com.crow.base.R.dimen.base_dp4)
        mTextPaint.letterSpacing = 0.2f
        mTextPaint.typeface = MangaXFontProvider.typeface(context, MangaXFontProvider.WEIGHT_BOLD) ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        mTextPaint.pathEffect = CornerPathEffect(dp3)
        mTextPaint.isFakeBoldText = true
    }


    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.apply {
            when(ComicCategories.CURRENT_AREA) {
                ComicCategories.CLOSE -> return
                ComicCategories.AREA_ADAPTIVE -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_STANDARD,
                        ComicCategories.READER_MODE_STRIPT,
                        ComicCategories.READER_MODE_PAGE_VERTICAL_TTB -> { drawLShapeVerticalView(mPrevString, mNextString) }
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> { drawLShapeVerticalView(mNextString, mPrevString) }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR -> { drawLeftRightHorizontalView(mPrevString, mNextString) }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL -> { drawLeftRightHorizontalView(mNextString, mPrevString) }
                    }
                }
                ComicCategories.AREA_LEFT_RIGHT -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL,
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> {
                            drawLeftRightHorizontalView(mNextString, mPrevString)
                        }
                        else ->  {
                            drawLeftRightHorizontalView(mPrevString, mNextString)
                        }
                    }
                }
                ComicCategories.AREA_L_SHAPE -> {
                    when(ComicCategories.CURRENT_READER_MODE) {
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL,
                        ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> {
                            drawLShapeVerticalView(mNextString, mPrevString)
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR -> {
                            drawLShapeHorizontalView(mPrevString, mNextString)
                        }
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                        ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL -> {
                            drawLShapeHorizontalView(mNextString, mPrevString)
                        }
                        ComicCategories.READER_MODE_PAGE_VERTICAL_TTB -> {
                            drawLShapeVerticalView(mPrevString, mNextString)
                        }
                        else ->  {
                            drawLShapeVerticalView(mPrevString, mNextString)
                        }
                    }
                }
            }
        }
    }

    private fun Canvas.drawLShapeVerticalView(prev: String, next: String) {
        val width = measuredWidth
        val height = measuredHeight
        // 横向边界取「中间区域宽度」算出来的中区，纵向仍三等分
        val averageWidth = ReaderAreaBounds.centerLeft(width)
        val averageHeight = ReaderAreaBounds.rowHeight(height)
        val y2 = averageHeight shl 1
        val x2 = ReaderAreaBounds.centerRight(width)
        val x2Float = x2.toFloat()
        val y2Float = y2.toFloat()
        val widthFloat = width.toFloat()
        val heightFloat = height.toFloat()
        val avgXFloat = averageWidth.toFloat()
        val avgYFloat = averageHeight.toFloat()
        mPath.apply {
            reset()
            mPathPaint.color = mGreen
            moveTo(0f, 0f)
            lineTo(0f, y2Float)
            lineTo(avgXFloat, y2Float)
            lineTo(avgXFloat, avgYFloat)
            lineTo(widthFloat, avgYFloat)
            lineTo(widthFloat, 0f)
            drawPath(this, mPathPaint)
            reset()
            mPathPaint.color = mBlue
            moveTo(widthFloat, heightFloat)
            lineTo(widthFloat, avgYFloat)
            lineTo(x2Float, avgYFloat)
            lineTo(x2Float, y2Float)
            lineTo(0f, y2Float)
            lineTo(0f, heightFloat)
            drawPath(this, mPathPaint)
            reset()
            mPathPaint.color = mRed
            moveTo(avgXFloat, avgYFloat)
            lineTo(x2Float, avgYFloat)
            lineTo(x2Float, y2Float)
            lineTo(avgXFloat, y2Float)
            lineTo(avgXFloat, avgYFloat)
            drawPath(this, mPathPaint)
        }
        val strokeWidthOffset = mLinePaint.strokeWidth / 2f
        drawLine(0f, y2Float, avgXFloat, y2Float, mLinePaint)
        drawLine(avgXFloat, y2Float - 1, avgXFloat, avgYFloat - strokeWidthOffset, mLinePaint)
        drawLine(avgXFloat, avgYFloat, widthFloat, avgYFloat, mLinePaint)
        drawLine(avgXFloat, y2Float, x2Float, y2Float, mLinePaint)
        drawLine(x2Float, y2Float + mLinePaint.strokeWidth / 2f, x2Float, avgYFloat + 1, mLinePaint)
        val textBaseLineOffsetY = calculateBaselineOffsetY(mTextPaint.fontMetrics)
        val textCenterX = widthFloat / 2 - (mTextPaint.measureText(prev) / 2)
        val textCenterAvgY = avgYFloat / 2 + textBaseLineOffsetY
        drawTextOutline(prev, textCenterX, textCenterAvgY)
        drawTextOutline(mOptionString, textCenterX,  y2Float - (y2Float - avgYFloat) / 2f + textBaseLineOffsetY)
        drawTextOutline(next, textCenterX,  heightFloat - (heightFloat - y2Float) / 2f + textBaseLineOffsetY)

    }

    /**
     * 横向阅读的 L 型示意：左右两条整高的带子 + 中间一列上下三分。
     *
     * 与 [drawLShapeVerticalView] 是同一张图转 90°：纵向版是上下两条整宽的带子、
     * 中间一行左右三分；横向版就是左右两条整高的带子、中间一列上下三分。
     */
    private fun Canvas.drawLShapeHorizontalView(prev: String, next: String) {
        val width = measuredWidth
        val height = measuredHeight
        val centerLeft = ReaderAreaBounds.centerLeft(width)
        val centerRight = ReaderAreaBounds.centerRight(width)
        val rowHeight = ReaderAreaBounds.rowHeight(height)
        val y1 = rowHeight.toFloat()
        val y2 = (rowHeight shl 1).toFloat()
        val x1 = centerLeft.toFloat()
        val x2 = centerRight.toFloat()
        val widthFloat = width.toFloat()
        val heightFloat = height.toFloat()

        // 上一页：左侧整高带子 + 中间列上三分之一
        mPath.reset()
        mPathPaint.color = mGreen
        mPath.apply {
            moveTo(0f, 0f)
            lineTo(x1, 0f)
            lineTo(x1, y1)
            lineTo(x2, y1)
            lineTo(x2, 0f)
            lineTo(widthFloat, 0f)
            lineTo(widthFloat, heightFloat)
            lineTo(x2, heightFloat)
            lineTo(x2, y1)
            lineTo(x1, y1)
            lineTo(x1, heightFloat)
            lineTo(0f, heightFloat)
            close()
            drawPath(this, mPathPaint)
        }

        // 下一页：右侧整高带子 + 中间列下三分之一
        mPath.reset()
        mPathPaint.color = mBlue
        mPath.apply {
            moveTo(widthFloat, 0f)
            lineTo(x2, 0f)
            lineTo(x2, y2)
            lineTo(x1, y2)
            lineTo(x1, 0f)
            lineTo(0f, 0f)
            lineTo(0f, heightFloat)
            lineTo(x1, heightFloat)
            lineTo(x1, y2)
            lineTo(x2, y2)
            lineTo(x2, heightFloat)
            lineTo(widthFloat, heightFloat)
            close()
            drawPath(this, mPathPaint)
        }

        // 中间：切工具栏
        mPath.reset()
        mPathPaint.color = mRed
        mPath.apply {
            moveTo(x1, y1)
            lineTo(x2, y1)
            lineTo(x2, y2)
            lineTo(x1, y2)
            close()
            drawPath(this, mPathPaint)
        }

        // 白色分割线
        drawLine(x1, 0f, x1, heightFloat, mLinePaint)
        drawLine(x2, 0f, x2, heightFloat, mLinePaint)
        drawLine(x1, y1, x2, y1, mLinePaint)
        drawLine(x1, y2, x2, y2, mLinePaint)

        // 文字：竖排，居中在各自区域
        val baselineOffset = calculateBaselineOffsetY(mTextPaint.fontMetrics)
        drawVerticalText(prev, x1 / 2f, heightFloat / 2f + baselineOffset)
        drawVerticalText(mOptionString, (x1 + x2) / 2f, heightFloat / 2f + baselineOffset)
        drawVerticalText(next, (x2 + widthFloat) / 2f, heightFloat / 2f + baselineOffset)
    }

    /** 竖排文字，按字符宽度居中在 [centerX]。 */
    private fun Canvas.drawVerticalText(text: String, centerX: Float, centerY: Float) {
        if (text.isEmpty()) return
        val charHalfWidth = mTextPaint.measureText(text.first().toString()) / 2f
        val textHeight = getVericalTextHeight(text, mTextPaint.fontMetrics)
        drawTextOutline(text, centerX - charHalfWidth, centerY - textHeight / 2f, true)
    }
    private fun Canvas.drawLeftRightHorizontalView(prev: String, next: String) {
        val width = measuredWidth
        val height = measuredHeight
        // 与点击判定同一套边界：中区宽度来自设置，左右两侧自动平分
        val averageWidth = ReaderAreaBounds.centerLeft(width)
        val x2 = ReaderAreaBounds.centerRight(width)
        val x2Float = x2.toFloat()
        val widthFloat = width.toFloat()
        val heightFloat = height.toFloat()
        val avgXFloat = averageWidth.toFloat()
        mPath.apply {
            reset()
            mPathPaint.color = mGreen
            moveTo(0f, 0f)
            lineTo(0f, heightFloat)
            lineTo(avgXFloat, heightFloat)
            lineTo(avgXFloat, 0f)
            lineTo(0f, 0f)
            drawPath(this, mPathPaint)
            reset()
            mPathPaint.color = mBlue
            moveTo(widthFloat, heightFloat)
            lineTo(widthFloat, heightFloat)
            lineTo(x2Float, heightFloat)
            lineTo(x2Float, 0f)
            lineTo(widthFloat, 0f)
            drawPath(this, mPathPaint)
            reset()
            mPathPaint.color = mRed
            moveTo(avgXFloat, 0f)
            lineTo(avgXFloat, heightFloat)
            lineTo(x2Float, heightFloat)
            lineTo(x2Float, 0f)
            lineTo(avgXFloat, 0f)
            drawPath(this, mPathPaint)
        }
        drawLine(avgXFloat, 0f, avgXFloat, heightFloat, mLinePaint)
        drawLine(x2Float, heightFloat, x2Float, 0f, mLinePaint)
        val textBaseLineOffsetY = calculateBaselineOffsetY(mTextPaint.fontMetrics)
        val textHalfWidth = (mTextPaint.measureText(prev.first().toString()) / 2)
        val textCenterX = avgXFloat / 2 + textHalfWidth
        val textCenterAvgY = heightFloat / 2 + textBaseLineOffsetY
        val textFontMetrics = mTextPaint.fontMetrics
        drawTextOutline(prev, textCenterX - textHalfWidth - textHalfWidth, textCenterAvgY - getVericalTextHeight(prev, textFontMetrics) / 2, true)
        drawTextOutline(mOptionString, x2Float - textCenterX,  textCenterAvgY - getVericalTextHeight(mOptionString, textFontMetrics) / 2, true)
        drawTextOutline(next, widthFloat - textCenterX,  textCenterAvgY - getVericalTextHeight(next, textFontMetrics) / 2, true)
    }

    /**
     * 计算 baseline 的相对文字中心的偏移量
     *
     * 2023-10-31 13:34:50 周二 下午
     * @author crowforkotlin
     */
    private fun calculateBaselineOffsetY(fontMetrics: FontMetrics): Float {
        return -fontMetrics.ascent / 2f - fontMetrics.descent / 2f
    }

    private fun Canvas.drawTextOutline(text: String, x: Float, y: Float, isVertical: Boolean = false) {
        if (isVertical) {
            val textHeight = getTextHeight(mTextPaint.fontMetrics)
            var textY = y
            text.forEach {
                val charString = it.toString()
                mTextPaint.color = mWhite
                mTextPaint.style = Paint.Style.STROKE
                drawText(charString, x, textY, mTextPaint)
                mTextPaint.color = mBlack
                mTextPaint.style = Paint.Style.FILL
                drawText(charString, x, textY, mTextPaint)
                textY += textHeight
            }
        } else {
            mTextPaint.color = mWhite
            mTextPaint.style = Paint.Style.STROKE
            drawText(text, x, y, mTextPaint)
            mTextPaint.color = mBlack
            mTextPaint.style = Paint.Style.FILL
            drawText(text, x, y, mTextPaint)
        }
    }

    /**
     * 获取文本高度：ascent绝对值 + descent
     *
     * 2023-11-29 17:01:15 周三 下午
     * @author crowforkotlin
     */
    fun getTextHeight(fontMetrics: FontMetrics) : Float {
        return fontMetrics.descent -fontMetrics.ascent
    }
    fun getVericalTextHeight(text:String, fontMetrics: FontMetrics): Float {
        return text.length * getTextHeight(fontMetrics)
    }
}