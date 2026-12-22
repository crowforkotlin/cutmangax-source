package com.crow.module_book.reader.novel

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints

/**
 * 一个正文块：一个段落的完整文本，以及它在整章连续排版里的纵向位置与高度。
 *
 * 这里存的是**完整段落**，不是切开的片段：渲染时把整段按全局位置摆上去、由栏位裁掉
 * 溢出部分。这样段落只排版一次，行距与段间距不会因为切片而重复计算。
 */
data class NovelBlock(
    val text: String,
    /** 相对整章顶部的位置（像素） */
    val top: Float,
    val height: Float,
)

/** 一栏：落在该栏纵向区间内的块，以及该栏在整章里的起点与高度。 */
data class NovelColumn(
    val blocks: List<NovelBlock>,
    val top: Float,
    val height: Float,
)

/** 一页：若干栏并排（单栏时只有一个元素）。 */
data class NovelPage(
    val columns: List<NovelColumn>,
)

/**
 * 把一章的段落排成连续版面，再切成「栏」，最后按每页栏数分组。
 *
 * 分两步：
 * 1. 逐段测量真实高度与每行行顶，得到整章连续排版的几何；块顶、块底、每个段落除首行外
 *    的每个行顶都是**允许切分的位置**。
 * 2. 从当前位置取「不超过 栏高 的最后一个切分位置」作为下一栏的栏顶。每 [columns] 栏
 *    合成一页。
 *
 * 为什么按"切分位置"而不是"每页装几行"：行高、段间距、字体留白都是渲染细节，靠行数
 * 推算迟早会差几行（差几行就是栏底一大块空白，或者最后一行被切掉一半）。这里的数字
 * 全部来自测量结果，切分点也落在真实行顶上，所以既不会空一大截，也不会切到半个字。
 *
 * 分栏与分页用的是同一套切分位置，所以两栏之间的接缝和页与页之间的接缝行为一致：
 * 跨栏的段落会在两栏各画一次，各自裁掉溢出部分。
 */
object NovelPaginator {
    /** 判断两个位置是否算同一处的容差（像素） */
    private const val TOLERANCE = 0.5f

    /**
     * @param columnWidthPx 单栏正文宽度（必须与渲染时的栏宽完全一致，否则测出的高度不准）
     * @param columnHeightPx 单栏可用高度
     * @param columns 每页几栏，1 或 2
     * @param paragraphSpacingPx 段间距（像素），算进块与块之间的空隙
     */
    fun paginate(
        measurer: TextMeasurer,
        paragraphs: List<String>,
        style: TextStyle,
        columnWidthPx: Int,
        columnHeightPx: Int,
        columns: Int,
        paragraphSpacingPx: Float,
        indent: Boolean,
    ): List<NovelPage> {
        if (paragraphs.isEmpty() || columnWidthPx <= 0 || columnHeightPx <= 0) return emptyList()
        val columnCount = columns.coerceIn(1, 2)

        val blocks = ArrayList<NovelBlock>(paragraphs.size)
        val breaks = ArrayList<Float>(paragraphs.size * 8)
        var cursor = 0f
        paragraphs.forEachIndexed { index, raw ->
            val text = if (indent) "\u3000\u3000$raw" else raw
            val layout =
                measurer.measure(
                    text = AnnotatedString(text),
                    style = style,
                    constraints = Constraints(maxWidth = columnWidthPx),
                )
            val height = layout.size.height.toFloat()
            blocks += NovelBlock(text, cursor, height)
            breaks += cursor
            breaks += cursor + height
            // 除首行外的行顶都可以切分（首行行顶就是块顶，已经加过）
            for (line in 1 until layout.lineCount) {
                breaks += cursor + layout.getLineTop(line)
            }
            cursor += height
            if (index != paragraphs.lastIndex) cursor += paragraphSpacingPx
        }
        val contentHeight = cursor
        if (contentHeight <= TOLERANCE) return emptyList()

        val sorted = dedupe(breaks)

        // 栏顶序列：每栏取「装得下的最后一个切分点」
        val columnTops = ArrayList<Float>()
        val columnHeight = columnHeightPx.toFloat()
        var top = 0f
        while (true) {
            columnTops += top
            val snapped = lastBreakWithin(sorted, top, top + columnHeight + TOLERANCE)
            // 没有可用切分点就按整栏高度硬切，保证栏顶一定前进，避免死循环
            val next = snapped ?: (top + columnHeight)
            if (next >= contentHeight - TOLERANCE) break
            top = next
        }

        // 一栏的底 = 下一栏的顶，不是「栏顶 + 一栏高度」。
        //
        // 切分点会落在比整栏高度更早的行顶上，所以「栏顶 + 一栏高度」总比真实栏底大；
        // 拿它当裁剪高度，栏底就会多露一段，把下一栏（或下一页）的首行露出来再截半行，
        // 同一行于是在两处各出现一次。
        val spans =
            columnTops.mapIndexed { index, columnTop ->
                columnTop to if (index + 1 < columnTops.size) columnTops[index + 1] else contentHeight
            }
        return spans.chunked(columnCount).map { group ->
            NovelPage(
                group.map { (columnTop, columnBottom) ->
                    NovelColumn(
                        blocks =
                            blocks.filter { block ->
                                block.top < columnBottom - TOLERANCE &&
                                    block.top + block.height > columnTop + TOLERANCE
                            },
                        top = columnTop,
                        height = columnBottom - columnTop,
                    )
                },
            )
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

    /** 取 (lower, upper] 区间内最大的切分点；没有则返回 null。 */
    private fun lastBreakWithin(
        breaks: List<Float>,
        lower: Float,
        upper: Float,
    ): Float? {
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
