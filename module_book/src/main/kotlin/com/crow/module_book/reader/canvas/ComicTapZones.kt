package com.crow.module_book.reader.canvas

import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.mangax.font.MangaXFontProvider
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories

enum class ComicTapAction {
    TOGGLE_CHROME,
    PREV,
    NEXT,
}

private enum class TapZoneShape {
    NONE,
    LEFT_RIGHT,
    LEFT_RIGHT_REVERSE,
    L_VERTICAL,
    L_VERTICAL_REVERSE,
    L_HORIZONTAL,
    L_HORIZONTAL_REVERSE,
}

/**
 * 统一确定当前「阅读方向 × 分区方式」下屏幕各点击区的作用。
 *
 * 点击判定 [resolveTapAction] 与提示图 [ComicGestureTipOverlay] 共用这一张映射表，
 * 避免调整中区宽度或切换方向后示意图与实际响应区域错位。
 */
private fun tapZoneShapeFor(
    readingMode: Int,
    areaMode: Int,
): TapZoneShape =
    when (areaMode) {
        ComicCategories.CLOSE -> TapZoneShape.NONE
        ComicCategories.AREA_ADAPTIVE ->
            when (readingMode) {
                ComicCategories.READER_MODE_STANDARD,
                ComicCategories.READER_MODE_STRIPT,
                ComicCategories.READER_MODE_PAGE_VERTICAL_TTB,
                -> TapZoneShape.L_VERTICAL
                ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> TapZoneShape.L_VERTICAL_REVERSE
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR,
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR,
                -> TapZoneShape.LEFT_RIGHT
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL,
                -> TapZoneShape.LEFT_RIGHT_REVERSE
                else -> TapZoneShape.NONE
            }
        ComicCategories.AREA_LEFT_RIGHT ->
            when (readingMode) {
                ComicCategories.READER_MODE_PAGE_VERTICAL_BTT,
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL,
                -> TapZoneShape.LEFT_RIGHT_REVERSE
                else -> TapZoneShape.LEFT_RIGHT
            }
        ComicCategories.AREA_L_SHAPE ->
            when (readingMode) {
                ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> TapZoneShape.L_VERTICAL_REVERSE
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL,
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL,
                -> TapZoneShape.L_HORIZONTAL_REVERSE
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR,
                ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR,
                -> TapZoneShape.L_HORIZONTAL
                else -> TapZoneShape.L_VERTICAL
            }
        else -> TapZoneShape.NONE
    }

private data class TapZoneBounds(
    val centerLeft: Float,
    val centerRight: Float,
    val row1Bottom: Float,
    val row2Bottom: Float,
)

private fun computeTapZoneBounds(
    width: Int,
    height: Int,
    areaRatio: Int,
): TapZoneBounds {
    val safeWidth = width.coerceAtLeast(1)
    val safeHeight = height.coerceAtLeast(1)
    val ratio =
        areaRatio.coerceIn(
            ReaderSetting.MIN_AREA_RATIO,
            ReaderSetting.MAX_AREA_RATIO,
        ) / 100f
    val centerWidth = (safeWidth * ratio).toInt().coerceIn(1, (safeWidth - 2).coerceAtLeast(1))
    val left = (safeWidth - centerWidth) / 2
    val right = left + centerWidth
    val row = safeHeight / 3
    return TapZoneBounds(
        centerLeft = left.toFloat(),
        centerRight = right.toFloat(),
        row1Bottom = row.toFloat(),
        row2Bottom = (row shl 1).toFloat(),
    )
}

fun resolveTapAction(
    x: Float,
    y: Float,
    width: Int,
    height: Int,
    readingMode: Int,
    areaMode: Int,
    areaRatio: Int,
): ComicTapAction {
    if (width <= 0 || height <= 0) return ComicTapAction.TOGGLE_CHROME
    val bounds = computeTapZoneBounds(width, height, areaRatio)
    return when (tapZoneShapeFor(readingMode, areaMode)) {
        TapZoneShape.NONE -> ComicTapAction.TOGGLE_CHROME
        TapZoneShape.LEFT_RIGHT ->
            when {
                x < bounds.centerLeft -> ComicTapAction.PREV
                x < bounds.centerRight -> ComicTapAction.TOGGLE_CHROME
                else -> ComicTapAction.NEXT
            }
        TapZoneShape.LEFT_RIGHT_REVERSE ->
            when {
                x < bounds.centerLeft -> ComicTapAction.NEXT
                x < bounds.centerRight -> ComicTapAction.TOGGLE_CHROME
                else -> ComicTapAction.PREV
            }
        TapZoneShape.L_VERTICAL ->
            when {
                y < bounds.row1Bottom -> ComicTapAction.PREV
                y < bounds.row2Bottom ->
                    when {
                        x < bounds.centerLeft -> ComicTapAction.PREV
                        x < bounds.centerRight -> ComicTapAction.TOGGLE_CHROME
                        else -> ComicTapAction.NEXT
                    }
                else -> ComicTapAction.NEXT
            }
        TapZoneShape.L_VERTICAL_REVERSE ->
            when {
                y < bounds.row1Bottom -> ComicTapAction.NEXT
                y < bounds.row2Bottom ->
                    when {
                        x < bounds.centerLeft -> ComicTapAction.NEXT
                        x < bounds.centerRight -> ComicTapAction.TOGGLE_CHROME
                        else -> ComicTapAction.PREV
                    }
                else -> ComicTapAction.PREV
            }
        TapZoneShape.L_HORIZONTAL ->
            when {
                x < bounds.centerLeft -> ComicTapAction.PREV
                x < bounds.centerRight ->
                    when {
                        y < bounds.row1Bottom -> ComicTapAction.PREV
                        y < bounds.row2Bottom -> ComicTapAction.TOGGLE_CHROME
                        else -> ComicTapAction.NEXT
                    }
                else -> ComicTapAction.NEXT
            }
        TapZoneShape.L_HORIZONTAL_REVERSE ->
            when {
                x < bounds.centerLeft -> ComicTapAction.NEXT
                x < bounds.centerRight ->
                    when {
                        y < bounds.row1Bottom -> ComicTapAction.PREV
                        y < bounds.row2Bottom -> ComicTapAction.TOGGLE_CHROME
                        else -> ComicTapAction.NEXT
                    }
                else -> ComicTapAction.PREV
            }
    }
}

private val ZonePrevColor = Color(0x6651CF66)
private val ZoneNextColor = Color(0x66339AF0)
private val ZoneCenterColor = Color(0x66FF6B6B)
private const val OUTLINE_BLACK = 0x8C000000.toInt()
private const val OUTLINE_WHITE = 0x8CFFFFFF.toInt()

/**
 * 阅读器手势点击区域提示浮层（Compose 版）。
 *
 * 切换阅读模式、修改分区方式或拖动中区宽度后自动淡入展示，2 秒后淡出。
 * 只负责绘制，不附加任何触摸监听，避免阻挡下方翻页或菜单点击。
 */
@Composable
fun ComicGestureTipOverlay(
    visible: Boolean,
    readingMode: Int,
    areaMode: Int,
    areaRatio: Int,
    modifier: Modifier = Modifier,
) {
    val shape = tapZoneShapeFor(readingMode, areaMode)
    val duration = BASE_ANIM_300L.toInt()
    val context = LocalContext.current
    val density = LocalDensity.current
    val optionLabel = stringResource(R.string.book_reader)
    val prevLabel = stringResource(R.string.book_prev_page)
    val nextLabel = stringResource(R.string.book_next_page)

    val textPaint =
        remember(context, density) {
            val dp3 = with(density) { 3.dp.toPx() }
            val dp4 = with(density) { 4.dp.toPx() }
            val sp24 = with(density) { 24.sp.toPx() }
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = sp24
                strokeWidth = dp4
                letterSpacing = 0.2f
                typeface = MangaXFontProvider.typeface(context, MangaXFontProvider.WEIGHT_BOLD)
                    ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                pathEffect = CornerPathEffect(dp3)
                isFakeBoldText = true
            }
        }

    AnimatedVisibility(
        visible = visible && shape != TapZoneShape.NONE,
        enter = fadeIn(tween(duration)),
        exit = fadeOut(tween(duration)),
        modifier = modifier,
    ) {
        val strokePx = with(density) { 3.dp.toPx() }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val b = computeTapZoneBounds(w.toInt(), h.toInt(), areaRatio)
            val x1 = b.centerLeft
            val x2 = b.centerRight
            val y1 = b.row1Bottom
            val y2 = b.row2Bottom

            when (shape) {
                TapZoneShape.NONE -> Unit
                TapZoneShape.LEFT_RIGHT ->
                    drawLeftRightTip(
                        w,
                        h,
                        x1,
                        x2,
                        strokePx,
                        textPaint,
                        prevLabel,
                        optionLabel,
                        nextLabel,
                    )
                TapZoneShape.LEFT_RIGHT_REVERSE ->
                    drawLeftRightTip(
                        w,
                        h,
                        x1,
                        x2,
                        strokePx,
                        textPaint,
                        nextLabel,
                        optionLabel,
                        prevLabel,
                    )
                TapZoneShape.L_VERTICAL ->
                    drawLVerticalTip(
                        w,
                        h,
                        x1,
                        x2,
                        y1,
                        y2,
                        strokePx,
                        textPaint,
                        prevLabel,
                        optionLabel,
                        nextLabel,
                    )
                TapZoneShape.L_VERTICAL_REVERSE ->
                    drawLVerticalTip(
                        w,
                        h,
                        x1,
                        x2,
                        y1,
                        y2,
                        strokePx,
                        textPaint,
                        nextLabel,
                        optionLabel,
                        prevLabel,
                    )
                TapZoneShape.L_HORIZONTAL ->
                    drawLHorizontalTip(
                        w,
                        h,
                        x1,
                        x2,
                        y1,
                        y2,
                        strokePx,
                        textPaint,
                        prevLabel,
                        optionLabel,
                        nextLabel,
                        reverseSides = false,
                    )
                TapZoneShape.L_HORIZONTAL_REVERSE ->
                    drawLHorizontalTip(
                        w,
                        h,
                        x1,
                        x2,
                        y1,
                        y2,
                        strokePx,
                        textPaint,
                        nextLabel,
                        optionLabel,
                        prevLabel,
                        reverseSides = true,
                    )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLeftRightTip(
    w: Float,
    h: Float,
    x1: Float,
    x2: Float,
    strokePx: Float,
    textPaint: Paint,
    leftText: String,
    centerText: String,
    rightText: String,
) {
    val leftPath =
        Path().apply {
            moveTo(0f, 0f)
            lineTo(0f, h)
            lineTo(x1, h)
            lineTo(x1, 0f)
            close()
        }
    val rightPath =
        Path().apply {
            moveTo(x2, 0f)
            lineTo(x2, h)
            lineTo(w, h)
            lineTo(w, 0f)
            close()
        }
    val centerPath =
        Path().apply {
            moveTo(x1, 0f)
            lineTo(x1, h)
            lineTo(x2, h)
            lineTo(x2, 0f)
            close()
        }
    drawPath(leftPath, ZonePrevColor)
    drawPath(rightPath, ZoneNextColor)
    drawPath(centerPath, ZoneCenterColor)
    drawLine(Color.White, Offset(x1, 0f), Offset(x1, h), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x2, 0f), Offset(x2, h), strokeWidth = strokePx)

    val native = drawContext.canvas.nativeCanvas
    drawVerticalCenteredLabel(native, textPaint, leftText, x1 / 2f, h / 2f)
    drawVerticalCenteredLabel(native, textPaint, centerText, (x1 + x2) / 2f, h / 2f)
    drawVerticalCenteredLabel(native, textPaint, rightText, (x2 + w) / 2f, h / 2f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLVerticalTip(
    w: Float,
    h: Float,
    x1: Float,
    x2: Float,
    y1: Float,
    y2: Float,
    strokePx: Float,
    textPaint: Paint,
    topText: String,
    centerText: String,
    bottomText: String,
) {
    val topPath =
        Path().apply {
            moveTo(0f, 0f)
            lineTo(0f, y2)
            lineTo(x1, y2)
            lineTo(x1, y1)
            lineTo(w, y1)
            lineTo(w, 0f)
            close()
        }
    val bottomPath =
        Path().apply {
            moveTo(w, h)
            lineTo(w, y1)
            lineTo(x2, y1)
            lineTo(x2, y2)
            lineTo(0f, y2)
            lineTo(0f, h)
            close()
        }
    val centerPath =
        Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y1)
            lineTo(x2, y2)
            lineTo(x1, y2)
            close()
        }
    drawPath(topPath, ZonePrevColor)
    drawPath(bottomPath, ZoneNextColor)
    drawPath(centerPath, ZoneCenterColor)

    val halfStroke = strokePx / 2f
    drawLine(Color.White, Offset(0f, y2), Offset(x1, y2), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x1, y2), Offset(x1, y1 - halfStroke), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x1, y1), Offset(w, y1), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x1, y2), Offset(x2, y2), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x2, y2 + halfStroke), Offset(x2, y1), strokeWidth = strokePx)

    val native = drawContext.canvas.nativeCanvas
    drawHorizontalCenteredLabel(native, textPaint, topText, w / 2f, y1 / 2f)
    drawHorizontalCenteredLabel(native, textPaint, centerText, w / 2f, (y1 + y2) / 2f)
    drawHorizontalCenteredLabel(native, textPaint, bottomText, w / 2f, (y2 + h) / 2f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLHorizontalTip(
    w: Float,
    h: Float,
    x1: Float,
    x2: Float,
    y1: Float,
    y2: Float,
    strokePx: Float,
    textPaint: Paint,
    leftText: String,
    centerText: String,
    rightText: String,
    reverseSides: Boolean,
) {
    val leftBand =
        Path().apply {
            moveTo(0f, 0f)
            lineTo(x1, 0f)
            lineTo(x1, h)
            lineTo(0f, h)
            close()
        }
    val topMid =
        Path().apply {
            moveTo(x1, 0f)
            lineTo(x2, 0f)
            lineTo(x2, y1)
            lineTo(x1, y1)
            close()
        }
    val midCenter =
        Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y1)
            lineTo(x2, y2)
            lineTo(x1, y2)
            close()
        }
    val bottomMid =
        Path().apply {
            moveTo(x1, y2)
            lineTo(x2, y2)
            lineTo(x2, h)
            lineTo(x1, h)
            close()
        }
    val rightBand =
        Path().apply {
            moveTo(x2, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(x2, h)
            close()
        }
    // 两侧带子随阅读方向交换角色，中间上下两块永远是上=前一页、下=下一页
    drawPath(leftBand, if (reverseSides) ZoneNextColor else ZonePrevColor)
    drawPath(rightBand, if (reverseSides) ZonePrevColor else ZoneNextColor)
    drawPath(topMid, ZonePrevColor)
    drawPath(bottomMid, ZoneNextColor)
    drawPath(midCenter, ZoneCenterColor)

    drawLine(Color.White, Offset(x1, 0f), Offset(x1, h), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x2, 0f), Offset(x2, h), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x1, y1), Offset(x2, y1), strokeWidth = strokePx)
    drawLine(Color.White, Offset(x1, y2), Offset(x2, y2), strokeWidth = strokePx)

    val native = drawContext.canvas.nativeCanvas
    drawVerticalCenteredLabel(native, textPaint, leftText, x1 / 2f, h / 2f)
    drawVerticalCenteredLabel(native, textPaint, centerText, (x1 + x2) / 2f, h / 2f)
    drawVerticalCenteredLabel(native, textPaint, rightText, (x2 + w) / 2f, h / 2f)
}

private fun drawHorizontalCenteredLabel(
    canvas: android.graphics.Canvas,
    paint: Paint,
    text: String,
    centerX: Float,
    centerY: Float,
) {
    if (text.isEmpty()) return
    val fm = paint.fontMetrics
    val baseline = centerY - (fm.ascent + fm.descent) / 2f
    val x = centerX - paint.measureText(text) / 2f
    paint.color = OUTLINE_WHITE
    paint.style = Paint.Style.STROKE
    canvas.drawText(text, x, baseline, paint)
    paint.color = OUTLINE_BLACK
    paint.style = Paint.Style.FILL
    canvas.drawText(text, x, baseline, paint)
}

private fun drawVerticalCenteredLabel(
    canvas: android.graphics.Canvas,
    paint: Paint,
    text: String,
    centerX: Float,
    centerY: Float,
) {
    if (text.isEmpty()) return
    val fm = paint.fontMetrics
    val lineHeight = fm.descent - fm.ascent
    val totalHeight = text.length * lineHeight
    val charHalfWidth = paint.measureText(text.first().toString()) / 2f
    val x = centerX - charHalfWidth
    var y = centerY - totalHeight / 2f - fm.ascent
    text.forEach { ch ->
        val s = ch.toString()
        paint.color = OUTLINE_WHITE
        paint.style = Paint.Style.STROKE
        canvas.drawText(s, x, y, paint)
        paint.color = OUTLINE_BLACK
        paint.style = Paint.Style.FILL
        canvas.drawText(s, x, y, paint)
        y += lineHeight
    }
}
