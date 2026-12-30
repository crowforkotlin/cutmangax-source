package com.crow.module_book.reader.novel

/** 正文位置以原始段落为准，排版缩进不参与偏移。 */
internal data class NovelParagraphTarget(
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val text: String,
)

/** 双栏与跨页块均保留完整段落，选区偏移需去掉排版缩进。 */
internal fun novelPagedSelectionTarget(
    chapterIndex: Int,
    block: NovelBlock,
    firstLineIndent: Boolean,
): NovelParagraphTarget = NovelParagraphTarget(chapterIndex, block.paragraphIndex, stripNovelParagraphIndent(block.text, firstLineIndent))

/** 空选区按整段处理，逆向选区按正文顺序归一化。 */
internal fun novelSelectionRange(
    text: String,
    start: Int,
    end: Int,
): IntRange {
    val a = minOf(start, end).coerceIn(0, text.length)
    val b = maxOf(start, end).coerceIn(0, text.length)
    if (a == b) return 0 until text.length
    val safeStart =
        if (a > 0 && a < text.length && Character.isLowSurrogate(text[a]) && Character.isHighSurrogate(text[a - 1])) {
            a - 1
        } else {
            a
        }
    val safeEnd =
        if (b > 0 && b < text.length && Character.isHighSurrogate(text[b - 1]) && Character.isLowSurrogate(text[b])) {
            b + 1
        } else {
            b
        }
    return safeStart until safeEnd
}

internal fun novelSelectionLocation(
    target: NovelParagraphTarget,
    range: IntRange,
): NovelLocation = NovelLocation(target.chapterIndex, target.paragraphIndex, range.first.coerceIn(0, target.text.length))

internal const val NOVEL_SELECTION_EXTERNAL_LIMIT = 4000

internal enum class NovelSelectionSendStatus { TOO_LONG, EMPTY, READY }

internal fun novelSelectionSendStatus(
    text: String,
    range: IntRange,
): NovelSelectionSendStatus {
    if (range.last - range.first >= NOVEL_SELECTION_EXTERNAL_LIMIT) return NovelSelectionSendStatus.TOO_LONG
    if (range.none { !text[it].isWhitespace() }) return NovelSelectionSendStatus.EMPTY
    return NovelSelectionSendStatus.READY
}
