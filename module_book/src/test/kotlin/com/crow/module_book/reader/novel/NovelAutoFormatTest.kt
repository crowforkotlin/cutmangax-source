package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelAutoFormatTest {
    @Test
    fun novelBodyParagraphsReturnsEmptyForEmptyInputAndInvalidRanges() {
        val empty = emptyList<String>()
        assertEquals(emptyList<String>(), novelBodyParagraphs(empty, 0, 0))
        assertEquals(emptyList<String>(), novelBodyParagraphs(empty, -1, 4))

        val lines = listOf("第一段", "第二段")
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, 0, 0))
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, 2, 2))
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, 2, 1))
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, -3, -1))
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, 5, 9))
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, Int.MIN_VALUE, Int.MIN_VALUE))
    }

    @Test
    fun novelBodyParagraphsClampsOutOfBoundsRanges() {
        val lines = listOf("甲", "乙", "丙")
        assertEquals(listOf("甲", "乙"), novelBodyParagraphs(lines, -5, 2))
        assertEquals(listOf("乙", "丙"), novelBodyParagraphs(lines, 1, 99))
        assertEquals(lines, novelBodyParagraphs(lines, Int.MIN_VALUE, Int.MAX_VALUE))
        assertEquals(listOf("丙"), novelBodyParagraphs(lines, 2, Int.MAX_VALUE))
        assertEquals(emptyList<String>(), novelBodyParagraphs(lines, Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test
    fun novelBodyParagraphsDropsPseudoBlankLinesAndTrimsMixedEdges() {
        val lines =
            listOf(
                "",
                " ",
                "\t\u3000\u200B\uFEFF\u2060",
                "\uFEFF \u200B\u2060\u3000 第一段 \u3000\u200B\u2060\uFEFF ",
                "\u200B\u2060\u3000\uFEFF",
                "  第二段\u3000带 内 空格  ",
            )
        val snapshot = lines.toList()
        assertEquals(
            listOf("第一段", "第二段\u3000带 内 空格"),
            novelBodyParagraphs(lines, 0, lines.size),
        )
        assertEquals(snapshot, lines)
    }

    @Test
    fun novelBodyParagraphsPreservesPunctuationSpacesAndEmoji() {
        val familyEmoji = "👨‍👩‍👧‍👦"
        val technologistEmoji = "👩🏽‍💻"
        val chinese = "「你好，世界！」……"
        val japanese = "日本語の文章。カタカナ・ひらがな、括弧（テスト）。"
        val lines =
            listOf(
                " \u200B$chinese 保留 内 空格 $familyEmoji\u3000",
                "\uFEFF$japanese—连接-符 $technologistEmoji\u2060 ",
            )
        assertEquals(
            listOf(
                "$chinese 保留 内 空格 $familyEmoji",
                "$japanese—连接-符 $technologistEmoji",
            ),
            novelBodyParagraphs(lines, 0, lines.size),
        )
    }

    @Test
    fun novelBodyParagraphsKeepsOriginalIndexesForCatalogBoundaries() {
        val lines =
            listOf(
                "目录",
                "第一章 标题",
                "\u200B",
                "第二章 标题",
                "第二章 正文第一段",
                " \uFEFF\u2060",
                "第二章 正文第二段",
            )
        // 服务端提供原始行号，必须先定位区间再清理其中的伪段落。
        assertEquals(
            listOf("目录", "第一章 标题", "第二章 标题"),
            novelBodyParagraphs(lines, 0, 4),
        )
        assertEquals(
            listOf("第二章 正文第一段", "第二章 正文第二段"),
            novelBodyParagraphs(lines, 4, 7),
        )
    }

    @Test
    fun novelBodyParagraphsMatchesLegacySemanticsForOrdinaryText() {
        val lines =
            listOf(
                "  序章  ",
                "\t第一段\u3000",
                "   ",
                "",
                "第二段 保留 中间 空格",
                "\u3000第三段，结束。 ",
            )
        val legacy = lines.subList(1, lines.size).map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals(legacy, novelBodyParagraphs(lines, 1, lines.size))
    }

    @Test
    fun novelAutoParagraphSpacingRoundsHalfFontSize() {
        assertEquals(6, novelAutoParagraphSpacing(12))
        assertEquals(7, novelAutoParagraphSpacing(13))
        assertEquals(7, novelAutoParagraphSpacing(14))
        assertEquals(8, novelAutoParagraphSpacing(15))
        assertEquals(8, novelAutoParagraphSpacing(16))
        assertEquals(15, novelAutoParagraphSpacing(29))
        assertEquals(15, novelAutoParagraphSpacing(30))
        assertEquals(16, novelAutoParagraphSpacing(31))
        assertEquals(16, novelAutoParagraphSpacing(32))
    }

    @Test
    fun novelAutoParagraphSpacingClampsFontSizeAndAvoidsOverflow() {
        for (size in listOf(Int.MIN_VALUE, -1, 0, 11)) {
            assertEquals(6, novelAutoParagraphSpacing(size))
        }
        for (size in listOf(33, 100, Int.MAX_VALUE)) {
            assertEquals(16, novelAutoParagraphSpacing(size))
        }
        for (size in listOf(Int.MIN_VALUE, 0, 12, 13, 31, 32, Int.MAX_VALUE)) {
            assertTrue(novelAutoParagraphSpacing(size) in 6..16)
        }
    }
}
