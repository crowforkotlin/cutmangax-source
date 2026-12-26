package com.crow.module_book.reader.novel

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints

/**
 * Compose 文本测量与纯 Kotlin 分页核心之间的适配层。
 *
 * 分页几何、行首字符、页面起始位置全部在 [NovelPaginationCore] 中计算，本对象只负责把
 * Compose 的 [TextLayoutResult] 转成与引擎无关的行数据。生产环境主线程使用
 * `rememberTextMeasurer()`，后台预分页则为每个任务单独创建 [TextMeasurer]，两者不共享实例。
 */
object NovelPaginator {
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
    ): List<NovelPage> =
        NovelPaginationCore.paginate(
            paragraphs = paragraphs,
            measurer = textMeasurerAdapter(measurer, style),
            columnWidthPx = columnWidthPx,
            columnHeightPx = columnHeightPx,
            columns = columns,
            paragraphSpacingPx = paragraphSpacingPx,
            indent = indent,
        )

    /** 把单个 [TextMeasurer] 包装成纯 Kotlin 测量接口。 */
    fun textMeasurerAdapter(
        measurer: TextMeasurer,
        style: TextStyle,
    ): NovelParagraphMeasurer =
        NovelParagraphMeasurer { displayText, maxWidthPx ->
            val layout =
                measurer.measure(
                    text = AnnotatedString(displayText),
                    style = style,
                    constraints = Constraints(maxWidth = maxWidthPx),
                )
            measuredParagraphFromLayout(layout)
        }

    /** 从 Compose 排版结果提取每行行顶/行高/行起止字符（显示文本坐标）。 */
    fun measuredParagraphFromLayout(layout: TextLayoutResult): NovelMeasuredParagraph {
        val lineCount = layout.lineCount
        val lines = ArrayList<NovelMeasuredLine>(lineCount)
        for (line in 0 until lineCount) {
            val top = layout.getLineTop(line)
            val bottom = layout.getLineBottom(line)
            lines +=
                NovelMeasuredLine(
                    top = top,
                    height = (bottom - top).coerceAtLeast(0f),
                    start = layout.getLineStart(line),
                    end = layout.getLineEnd(line, visibleEnd = true),
                )
        }
        return NovelMeasuredParagraph(layout.size.height.toFloat(), lines)
    }

    /** 把 Compose 排版结果换算为原始段落坐标，供滚动模式记录/恢复字符位置。 */
    fun metricsFromLayout(
        layout: TextLayoutResult,
        indentPrefixLength: Int,
        rawLength: Int,
    ): NovelParagraphMetrics =
        measuredParagraphFromLayout(layout).toOriginalMetrics(indentPrefixLength, rawLength)

    /** 按当前样式与宽度测量单个段落，用于滚动恢复时计算目标行顶像素。 */
    fun measureParagraphMetrics(
        measurer: TextMeasurer,
        displayText: String,
        style: TextStyle,
        maxWidthPx: Int,
        indentPrefixLength: Int,
        rawLength: Int,
    ): NovelParagraphMetrics {
        val layout =
            measurer.measure(
                text = AnnotatedString(displayText),
                style = style,
                constraints = Constraints(maxWidth = maxWidthPx),
            )
        return metricsFromLayout(layout, indentPrefixLength, rawLength)
    }
}
