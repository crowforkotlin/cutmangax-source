package com.crow.module_book.reader.novel

/** 测量引擎返回的原始行信息，字符下标以实际排版的显示文本为准。 */
data class NovelMeasuredLine(
    val top: Float,
    val height: Float,
    val start: Int,
    val end: Int,
)

/** 一段文本的原始测量结果。 */
data class NovelMeasuredParagraph(
    val height: Float,
    val lines: List<NovelMeasuredLine>,
)

/** 测量适配接口：生产环境由 Compose 文本测量实现，测试可注入纯 Kotlin 假实现。 */
fun interface NovelParagraphMeasurer {
    fun measure(
        displayText: String,
        maxWidthPx: Int,
    ): NovelMeasuredParagraph
}

/** 换算到原始段落坐标后的行信息。 */
data class NovelLineMetrics(
    val top: Float,
    val height: Float,
    val start: Int,
    val end: Int,
)

/** 换算到原始段落坐标后的段落测量结果。 */
data class NovelParagraphMetrics(
    val height: Float,
    val lines: List<NovelLineMetrics>,
)

/** 把显示文本坐标（含首行缩进）换算回原始段落的字符下标。 */
fun NovelMeasuredParagraph.toOriginalMetrics(
    indentPrefixLength: Int,
    rawLength: Int,
): NovelParagraphMetrics {
    val safeRawLength = rawLength.coerceAtLeast(0)
    val converted = ArrayList<NovelLineMetrics>(lines.size)
    for (line in lines) {
        val start = (line.start - indentPrefixLength).coerceIn(0, safeRawLength)
        val end = (line.end - indentPrefixLength).coerceIn(start, safeRawLength)
        converted +=
            NovelLineMetrics(
                top = line.top,
                height = line.height,
                start = start,
                end = end,
            )
    }
    if (converted.isEmpty()) {
        converted += NovelLineMetrics(0f, height, 0, safeRawLength)
    }
    return NovelParagraphMetrics(height, converted)
}

/** 把 Compose 行数据统一成纯 Kotlin 结构，便于滚动与分页共用。 */
fun buildNovelParagraphMetrics(
    height: Float,
    lineTops: List<Float>,
    lineHeights: List<Float>,
    lineStarts: List<Int>,
    lineEnds: List<Int>,
    indentPrefixLength: Int,
    rawLength: Int,
): NovelParagraphMetrics {
    val count = lineTops.size
    val lines = ArrayList<NovelLineMetrics>(count)
    for (i in 0 until count) {
        val displayStart = lineStarts.getOrElse(i) { 0 }
        val displayEnd = lineEnds.getOrElse(i) { displayStart }
        val start = (displayStart - indentPrefixLength).coerceIn(0, rawLength.coerceAtLeast(0))
        val end = (displayEnd - indentPrefixLength).coerceIn(start, rawLength.coerceAtLeast(0))
        lines +=
            NovelLineMetrics(
                top = lineTops[i],
                height = lineHeights.getOrElse(i) { 0f },
                start = start,
                end = end,
            )
    }
    if (lines.isEmpty()) {
        lines += NovelLineMetrics(0f, height, 0, rawLength.coerceAtLeast(0))
    }
    return NovelParagraphMetrics(height, lines)
}

/** 分页后的一个行块：记录该行在原始段落里的起止字符。 */
data class NovelLine(
    val top: Float,
    val height: Float,
    val startOffset: Int,
    val endOffset: Int,
)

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
    val paragraphIndex: Int = 0,
    val lines: List<NovelLine> = emptyList(),
)

/** 一栏：落在该栏纵向区间内的块，以及该栏在整章里的起点与高度。 */
data class NovelColumn(
    val blocks: List<NovelBlock>,
    val top: Float,
    val height: Float,
)

/** 一页起始处在章内的段落与字符位置。 */
data class NovelPageStart(
    val paragraphIndex: Int,
    val charOffset: Int,
)

/** 一页：若干栏并排（单栏时只有一个元素），以及该页起始位置。 */
data class NovelPage(
    val columns: List<NovelColumn>,
    val start: NovelPageStart = NovelPageStart(0, 0),
)

/**
 * 纯 Kotlin 分页核心。
 *
 * 分两步：
 * 1. 逐段测量真实高度与每行行顶/行首字符，得到整章连续排版的几何；块顶、块底、每个
 *    段落除首行外的每个行顶都是允许切分的位置，同时记录每页起始对应的段落与字符偏移。
 * 2. 从当前位置取「不超过栏高的最后一个切分位置」作为下一栏的栏顶，每 [columns] 栏合成一页。
 *
 * 与 Compose 解耦后，长段落、缩进、双栏、跨页字符定位都能用合成数据直接回归测试。
 */
object NovelPaginationCore {
    /** 判断两个位置是否算同一处的容差（像素） */
    private const val TOLERANCE = 0.5f

    fun paginate(
        paragraphs: List<String>,
        measurer: NovelParagraphMeasurer,
        columnWidthPx: Int,
        columnHeightPx: Int,
        columns: Int,
        paragraphSpacingPx: Float,
        indent: Boolean,
    ): List<NovelPage> {
        if (paragraphs.isEmpty() || columnWidthPx <= 0 || columnHeightPx <= 0) return emptyList()
        val columnCount = columns.coerceIn(1, 2)
        val indentPrefix = if (indent) "\u3000\u3000" else ""
        val indentLength = indentPrefix.length

        val blocks = ArrayList<NovelBlock>(paragraphs.size)
        val breaks = ArrayList<Float>(paragraphs.size * 8)
        var cursor = 0f
        paragraphs.forEachIndexed { index, raw ->
            val displayText = indentPrefix + raw
            val measured = measurer.measure(displayText, columnWidthPx)
            val metrics = measured.toOriginalMetrics(indentLength, raw.length)
            val height = metrics.height.coerceAtLeast(0f)
            val lines =
                metrics.lines.map { line ->
                    NovelLine(
                        top = line.top,
                        height = line.height,
                        startOffset = line.start,
                        endOffset = line.end,
                    )
                }
            blocks +=
                NovelBlock(
                    text = displayText,
                    top = cursor,
                    height = height,
                    paragraphIndex = index,
                    lines = lines,
                )
            breaks += cursor
            breaks += cursor + height
            // 除首行外的行顶都可以切分（首行行顶就是块顶，已经加过）
            for (lineIndex in 1 until metrics.lines.size) {
                breaks += cursor + metrics.lines[lineIndex].top
            }
            cursor += height
            if (index != paragraphs.lastIndex) cursor += paragraphSpacingPx
        }
        val contentHeight = cursor
        if (contentHeight <= TOLERANCE) return emptyList()

        val sorted = dedupeBreaks(breaks)

        // 栏顶序列：每栏取「装得下的最后一个切分点」
        val columnTops = ArrayList<Float>()
        val columnHeight = columnHeightPx.toFloat()
        var top = 0f
        var guard = 0
        while (guard++ < 100000) {
            columnTops += top
            val snapped = lastBreakWithin(sorted, top, top + columnHeight + TOLERANCE)
            // 没有可用切分点就按整栏高度硬切，保证栏顶一定前进，避免死循环
            val next = snapped ?: (top + columnHeight)
            if (next >= contentHeight - TOLERANCE) break
            if (next <= top + TOLERANCE) {
                top += columnHeight
                continue
            }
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
        return buildPages(blocks, spans, columnCount)
    }

    internal fun buildPages(
        blocks: List<NovelBlock>,
        spans: List<Pair<Float, Float>>,
        columnCount: Int,
    ): List<NovelPage> {
        // 某一长段可能横跨多栏。只有整段离开视口后才能前移起点，避免每一栏重新扫描整章。
        var first = 0
        var end = 0
        val columns =
            spans.mapNotNull { (top, bottom) ->
                while (first < blocks.size && blocks[first].top + blocks[first].height <= top + TOLERANCE) first++
                end = maxOf(first, end)
                while (end < blocks.size && blocks[end].top < bottom - TOLERANCE) end++
                if (end == first) null else NovelColumn(blocks.subList(first, end), top, bottom - top)
            }
        val singles = columns.map { column -> NovelPage(listOf(column), locationAt(column.top, column.blocks)) }
        return groupPages(singles, columnCount, false)
    }

    /** 按已分页的单栏组合屏幕，不重新测量正文或复制段落。 */
    internal fun groupPages(
        singles: List<NovelPage>,
        columnCount: Int,
        halfStep: Boolean,
    ): List<NovelPage> {
        if (columnCount <= 1 || singles.size <= 1) return singles
        val count = if (halfStep) singles.size - 1 else (singles.size + 1) / 2
        return List(count) { index ->
            val first = if (halfStep) index else index * 2
            val page = singles[first]
            val next = singles.getOrNull(first + 1)
            if (next == null) page else NovelPage(listOf(page.columns.single(), next.columns.single()), page.start)
        }
    }

    /** 把整章纵向像素位置映射为段落与原始段落字符偏移。 */
    fun locationAt(
        top: Float,
        blocks: List<NovelBlock>,
    ): NovelPageStart {
        if (blocks.isEmpty()) return NovelPageStart(0, 0)
        var chosen = blocks.last()
        for (block in blocks) {
            if (top < block.top + block.height - TOLERANCE) {
                chosen = block
                break
            }
        }
        val local = (top - chosen.top).coerceAtLeast(0f)
        var low = 0
        var high = chosen.lines.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (chosen.lines[mid].top <= local + TOLERANCE) low = mid + 1 else high = mid
        }
        val line = chosen.lines.getOrNull((low - 1).coerceAtLeast(0))
        return NovelPageStart(
            paragraphIndex = chosen.paragraphIndex,
            charOffset = line?.startOffset ?: 0,
        )
    }

    /** 在已分页结果中查找包含目标统一位置的页；目标超出末尾时落在最后一页。 */
    fun pageIndexForLocation(
        pages: List<NovelPage>,
        paragraphIndex: Int,
        charOffset: Int,
    ): Int {
        if (pages.isEmpty()) return 0
        val targetParagraph = paragraphIndex.coerceAtLeast(0)
        val targetOffset = charOffset.coerceAtLeast(0)
        var low = 0
        var high = pages.size
        while (low < high) {
            val mid = (low + high) ushr 1
            val start = pages[mid].start
            val before =
                start.paragraphIndex < targetParagraph ||
                    (start.paragraphIndex == targetParagraph && start.charOffset <= targetOffset)
            if (before) low = mid + 1 else high = mid
        }
        return (low - 1).coerceAtLeast(0)
    }

    fun pageStartLocation(
        chapterIndex: Int,
        page: NovelPage,
    ): NovelLocation =
        NovelLocation(
            chapterIndex = chapterIndex,
            paragraphIndex = page.start.paragraphIndex,
            charOffset = page.start.charOffset,
        )

    private fun dedupeBreaks(values: List<Float>): List<Float> {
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

/** 滚动/逐页共用的行内定位：纵向像素 ↔ 原始段落字符偏移。 */
object NovelLocationMapper {
    private const val TOLERANCE = 0.5f

    /** 根据段落内纵向像素偏移，取该处所在行的行首字符偏移。 */
    fun charOffsetAtY(
        metrics: NovelParagraphMetrics,
        yPx: Float,
        rawLength: Int,
    ): Int {
        val lines = metrics.lines
        if (lines.isEmpty()) return 0
        val y = yPx.coerceAtLeast(0f)
        val line = lines.lastOrNull { it.top <= y + TOLERANCE } ?: lines.first()
        return line.start.coerceIn(0, rawLength.coerceAtLeast(0))
    }

    /** 找到包含该字符偏移的行，返回该行行顶相对段落顶部的像素位置。 */
    fun lineTopForChar(
        metrics: NovelParagraphMetrics,
        charOffset: Int,
        rawLength: Int,
    ): Float {
        val lines = metrics.lines
        if (lines.isEmpty()) return 0f
        val target = charOffset.coerceIn(0, rawLength.coerceAtLeast(0))
        val exact = lines.firstOrNull { target >= it.start && target < it.end }
        val line = exact ?: lines.lastOrNull { it.start <= target } ?: lines.first()
        return line.top.coerceAtLeast(0f)
    }
}

/** 分页内容键：章节内容变化时让旧缓存键失效，避免同章号复用到旧正文。 */
fun novelContentKey(paragraphs: List<String>): String {
    var hash = 17L
    for (paragraph in paragraphs) {
        hash = hash * 31L + paragraph.hashCode().toLong()
        hash = hash * 31L + paragraph.length.toLong()
    }
    return "${paragraphs.size}:$hash"
}

/** 版式键：宽高、栏数、字体与间距任一变化都必须重新分页。 */
fun novelLayoutKey(
    columnWidthPx: Int,
    columnHeightPx: Int,
    columns: Int,
    fontSize: Int,
    lineHeightPercent: Int,
    paragraphSpacing: Int,
    sidePadding: Int,
    firstLineIndent: Boolean,
    justify: Boolean,
    fontFamilyId: Int,
    density: Float = 1f,
    fontScale: Float = 1f,
): String =
    buildString {
        append(columnWidthPx).append('|')
        append(columnHeightPx).append('|')
        append(columns).append('|')
        append(fontSize).append('|')
        append(lineHeightPercent).append('|')
        append(paragraphSpacing).append('|')
        append(sidePadding).append('|')
        append(firstLineIndent).append('|')
        append(justify).append('|')
        append(fontFamilyId).append('|')
        append(density).append('|')
        append(fontScale)
    }

/** 一栏至少要放得下这么多个汉字，否则分两栏只会让人读得更累 */
private const val MIN_COLUMN_CHARS = 25

/** 一栏太矮时不分栏：一屏只剩十来行，翻页比读还勤 */
private const val MIN_COLUMN_HEIGHT_DP = 480f

/** 宽高比不到这个值（竖屏、接近方形）不分栏 */
private const val MIN_SPREAD_ASPECT = 1.2f

/** 两栏之间的默认间距（dp），与界面实际使用的 32.dp 保持一致。 */
const val NOVEL_COLUMN_GUTTER_DP = 32f

/**
 * 逐页模式下每页分几栏。
 *
 * 三个条件同时满足才分两栏：屏幕够宽（宽高比 ≥ 1.2）、够高（单栏 ≥ 480dp）、
 * 且每栏还能放下 25 个汉字。否则一律单栏——分栏是为了减少翻页次数，
 * 不是为了把字挤成一条窄缝。
 */
fun novelColumnCount(
    dualColumn: Boolean,
    widthDp: Float,
    heightDp: Float,
    fontSize: Int,
    gutterDp: Float = NOVEL_COLUMN_GUTTER_DP,
): Int {
    if (!dualColumn) return 1
    if (heightDp < MIN_COLUMN_HEIGHT_DP) return 1
    if (widthDp < heightDp * MIN_SPREAD_ASPECT) return 1
    val minColumnWidth = fontSize * MIN_COLUMN_CHARS
    return if (widthDp >= minColumnWidth * 2 + gutterDp) 2 else 1
}
