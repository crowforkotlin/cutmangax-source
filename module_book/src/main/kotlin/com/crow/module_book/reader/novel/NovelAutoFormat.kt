package com.crow.module_book.reader.novel

import com.crow.module_book.model.entity.comic.reader.ReaderSetting

private const val ZERO_WIDTH_SPACE = '\u200B'
private const val BYTE_ORDER_MARK = '\uFEFF'
private const val WORD_JOINER = '\u2060'

/**
 * 按原始行号截取正文区间，并清理行首尾的复制噪声。
 *
 * 先按原始行号裁剪区间再过滤伪段落，避免目录定位因删行而错位。
 */
internal fun novelBodyParagraphs(
    lines: List<String>,
    start: Int,
    end: Int,
): List<String> {
    val from = start.coerceIn(0, lines.size)
    val to = end.coerceIn(0, lines.size)
    if (from >= to) {
        return emptyList()
    }

    val paragraphs = ArrayList<String>(to - from)
    for (index in from until to) {
        val paragraph = trimParagraphEdges(lines[index])
        if (paragraph.isNotEmpty()) {
            paragraphs.add(paragraph)
        }
    }
    return paragraphs
}

/**
 * 按半个字号向上取整计算段间距。
 */
fun novelAutoParagraphSpacing(fontSize: Int): Int {
    // 先限制字号再计算，避免极端整数在加一时溢出。
    val clampedFontSize = fontSize.coerceIn(ReaderSetting.NOVEL_FONT_MIN, ReaderSetting.NOVEL_FONT_MAX)
    return (clampedFontSize + 1) / 2
}

// 仅清理行首尾，保留段内排版和表情连接符。
private fun trimParagraphEdges(line: String): String = line.trim(::isParagraphEdge)

private fun isParagraphEdge(char: Char): Boolean =
    char.isWhitespace() ||
        char == ZERO_WIDTH_SPACE ||
        char == BYTE_ORDER_MARK ||
        char == WORD_JOINER
