package com.crow.module_book.reader.novel

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints

/**
 * 一个正文块：一个段落的完整文本，以及它在整章连续排版里的纵向位置与高度。
 *
 * 注意这里存的是**完整段落**，不是切开的片段：翻页渲染时把整段按全局位置摆上去、
 * 由页面裁掉溢出部分。这样页与页之间不存在"重新排版"的切片，段落高度、行距、
 * 段间距都只算一次，不会因为切片产生误差。
 */
data class NovelBlock(
    val text: String,
    /** 相对整章顶部的位置（像素） */
    val top: Float,
    val height: Float,
)

/** 一页：落在该页区间内的块，以及该页在整章里的起点与高度。 */
data class NovelPage(
    val blocks: List<NovelBlock>,
    val top: Float,
    val height: Float,
)

/**
 * 把一章的段落排成连续版面，再切成页。
 *
 * 两步走：
 * 1. 逐段测量出真实高度与每行行顶，得到一条"整章连续排版"的几何：块顶、块底、
 *    以及每个段落除首行外的每个行顶——这些是**允许切页的位置**。
 * 2. 每页从上一页的页顶开始，取"不超过 页顶 + 一屏高度 的最后一个切页位置"作为下一页页顶。
 *
 * 为什么不用"每页装几行"来装箱：行高、段间距、字体留白都是渲染细节，靠行数推算
 * 迟早会和真实排版差几行（差几行就是页底一大块空白，或者最后一行被截掉一半）。
 * 这里所有的数字都来自测量结果，切页点也落在真实行顶上，所以既不会空一大截，
 * 也不会切到半个字。
 */
object NovelPaginator {

    /** 判断两个位置是否算同一处的容差（像素） */
    private const val TOLERANCE = 0.5f

    /**
     * @param widthPx 正文宽度（必须与渲染时的宽度完全一致，否则测量出来的高度不准）
     * @param pageHeightPx 一页的可用高度
     * @param paragraphSpacingPx 段间距（像素），算进块与块之间的空隙
     */
    fun paginate(
        measurer: TextMeasurer,
        paragraphs: List<String>,
        style: TextStyle,
        widthPx: Int,
        pageHeightPx: Int,
        paragraphSpacingPx: Float,
        indent: Boolean,
    ): List<NovelPage> {
        if (paragraphs.isEmpty() || widthPx <= 0 || pageHeightPx <= 0) return emptyList()

        val blocks = ArrayList<NovelBlock>(paragraphs.size)
        val breaks = ArrayList<Float>(paragraphs.size * 8)
        var cursor = 0f
        paragraphs.forEachIndexed { index, raw ->
            val text = if (indent) "\u3000\u3000$raw" else raw
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = style,
                constraints = Constraints(maxWidth = widthPx),
            )
            val height = layout.size.height.toFloat()
            blocks += NovelBlock(text, cursor, height)
            breaks += cursor
            breaks += cursor + height
            // 除首行外的行顶都可以切页（首行行顶就是块顶，已经加过）
            for (line in 1 until layout.lineCount) {
                breaks += cursor + layout.getLineTop(line)
            }
            cursor += height
            if (index != paragraphs.lastIndex) cursor += paragraphSpacingPx
        }
        val contentHeight = cursor
        if (contentHeight <= TOLERANCE) return emptyList()

        val sorted = dedupe(breaks)

        // 页顶序列：每页取"装得下的最后一个切页点"
        val pageTops = ArrayList<Float>()
        pageTops += 0f
        var top = 0f
        val pageHeight = pageHeightPx.toFloat()
        while (top < contentHeight - TOLERANCE) {
            val limit = top + pageHeight
            val snapped = lastBreakWithin(sorted, top, limit + TOLERANCE)
            // 没有可用切页点就按整屏硬切，保证页顶一定前进，避免死循环
            val next = snapped ?: limit
            if (next >= contentHeight - TOLERANCE) break
            pageTops += next
            top = next
        }

        return pageTops.mapIndexed { index, pageTop ->
            val bottom = if (index + 1 < pageTops.size) {
                pageTops[index + 1]
            } else {
                minOf(pageTop + pageHeight, contentHeight)
            }
            val visible = blocks.filter { block ->
                block.top < bottom - TOLERANCE && block.top + block.height > pageTop + TOLERANCE
            }
            NovelPage(visible, pageTop, bottom - pageTop)
        }
    }

    private fun dedupe(values: List<Float>): List<Float> {
        val sorted = values.filter { it > TOLERANCE }.sorted()
        val result = ArrayList<Float>(sorted.size)
        for (value in sorted) {
            if (result.isEmpty() || value - result.last() >= TOLERANCE) result += value
        }
        return result
    }

    /** 取 (lower, upper] 区间内最大的切页点；没有则返回 null。 */
    private fun lastBreakWithin(breaks: List<Float>, lower: Float, upper: Float): Float? {
        var low = 0
        var high = breaks.size - 1
        var found: Float? = null
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (breaks[mid] <= upper) {
                if (breaks[mid] > lower + TOLERANCE) found = breaks[mid]
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }
}
