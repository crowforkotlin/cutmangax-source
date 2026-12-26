package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelPaginationCoreTest {
    /** 固定每行字符数与行高的合成测量器，不依赖 Compose/Android。 */
    private class FixedLineMeasurer(
        private val charsPerLine: Int,
        private val lineHeight: Float,
    ) : NovelParagraphMeasurer {
        override fun measure(
            displayText: String,
            maxWidthPx: Int,
        ): NovelMeasuredParagraph {
            val length = displayText.length
            val lineCount = maxOf(1, (length + charsPerLine - 1) / charsPerLine)
            val lines = ArrayList<NovelMeasuredLine>(lineCount)
            for (index in 0 until lineCount) {
                val start = index * charsPerLine
                val end = minOf(length, start + charsPerLine)
                lines +=
                    NovelMeasuredLine(
                        top = index * lineHeight,
                        height = lineHeight,
                        start = start,
                        end = end,
                    )
            }
            return NovelMeasuredParagraph(lineCount * lineHeight, lines)
        }
    }

    @Test
    fun longParagraphWithIndentMapsPageStartsToOriginalCharOffsets() {
        val raw = "a".repeat(100)
        val pages =
            NovelPaginationCore.paginate(
                paragraphs = listOf(raw),
                measurer = FixedLineMeasurer(charsPerLine = 10, lineHeight = 20f),
                columnWidthPx = 100,
                columnHeightPx = 45,
                columns = 1,
                paragraphSpacingPx = 0f,
                indent = true,
            )

        // 11 行（含缩进后 102 字符），每栏 2 行，共 6 页
        assertEquals(6, pages.size)
        assertEquals(NovelPageStart(0, 0), pages[0].start)
        assertEquals(NovelPageStart(0, 18), pages[1].start)
        assertEquals(NovelPageStart(0, 38), pages[2].start)
        assertEquals(NovelPageStart(0, 58), pages[3].start)
        assertEquals(NovelPageStart(0, 78), pages[4].start)
        assertEquals(NovelPageStart(0, 98), pages[5].start)

        val block = pages[0].columns[0].blocks.single()
        assertEquals("\u3000\u3000$raw", block.text)
        assertEquals(11, block.lines.size)
        assertEquals(0, block.lines[0].startOffset)
        assertEquals(8, block.lines[1].startOffset)
        assertEquals(18, block.lines[2].startOffset)
        assertEquals(98, block.lines[10].startOffset)
        assertEquals(100, block.lines[10].endOffset)
    }

    @Test
    fun longParagraphWithoutIndentMapsPageStartsDirectly() {
        val raw = "b".repeat(100)
        val pages =
            NovelPaginationCore.paginate(
                paragraphs = listOf(raw),
                measurer = FixedLineMeasurer(charsPerLine = 10, lineHeight = 20f),
                columnWidthPx = 100,
                columnHeightPx = 45,
                columns = 1,
                paragraphSpacingPx = 0f,
                indent = false,
            )
        assertEquals(5, pages.size)
        assertEquals(NovelPageStart(0, 0), pages[0].start)
        assertEquals(NovelPageStart(0, 20), pages[1].start)
        assertEquals(NovelPageStart(0, 40), pages[2].start)
        assertEquals(NovelPageStart(0, 60), pages[3].start)
        assertEquals(NovelPageStart(0, 80), pages[4].start)
    }

    @Test
    fun pageIndexForLocationFindsContainingPageForLongParagraph() {
        val raw = "c".repeat(100)
        val pages =
            NovelPaginationCore.paginate(
                paragraphs = listOf(raw),
                measurer = FixedLineMeasurer(charsPerLine = 10, lineHeight = 20f),
                columnWidthPx = 100,
                columnHeightPx = 45,
                columns = 1,
                paragraphSpacingPx = 0f,
                indent = true,
            )
        assertEquals(0, NovelPaginationCore.pageIndexForLocation(pages, 0, 0))
        assertEquals(0, NovelPaginationCore.pageIndexForLocation(pages, 0, 17))
        assertEquals(1, NovelPaginationCore.pageIndexForLocation(pages, 0, 18))
        assertEquals(1, NovelPaginationCore.pageIndexForLocation(pages, 0, 37))
        assertEquals(2, NovelPaginationCore.pageIndexForLocation(pages, 0, 38))
        assertEquals(5, NovelPaginationCore.pageIndexForLocation(pages, 0, 98))
        assertEquals(5, NovelPaginationCore.pageIndexForLocation(pages, 0, 999))
    }

    @Test
    fun paragraphSpacingCreatesPageStartingAtNextParagraph() {
        val pages =
            NovelPaginationCore.paginate(
                paragraphs = listOf("aaa", "bbb"),
                measurer = FixedLineMeasurer(charsPerLine = 10, lineHeight = 20f),
                columnWidthPx = 100,
                columnHeightPx = 30,
                columns = 1,
                paragraphSpacingPx = 5f,
                indent = false,
            )
        assertEquals(2, pages.size)
        assertEquals(NovelPageStart(0, 0), pages[0].start)
        assertEquals(NovelPageStart(1, 0), pages[1].start)
        assertEquals(1, pages[0].columns[0].blocks.size)
        assertEquals(1, pages[1].columns[0].blocks.size)
        assertEquals(
            "bbb",
            pages[1]
                .columns[0]
                .blocks
                .single()
                .text,
        )
    }

    @Test
    fun dualColumnGroupsTwoColumnsIntoOnePage() {
        val pages =
            NovelPaginationCore.paginate(
                paragraphs = listOf("d".repeat(40)),
                measurer = FixedLineMeasurer(charsPerLine = 10, lineHeight = 20f),
                columnWidthPx = 100,
                columnHeightPx = 45,
                columns = 2,
                paragraphSpacingPx = 0f,
                indent = false,
            )
        assertEquals(1, pages.size)
        assertEquals(2, pages[0].columns.size)
        assertEquals(0f, pages[0].columns[0].top, 0f)
        assertEquals(40f, pages[0].columns[1].top, 0f)
        assertEquals(40f, pages[0].columns[0].height, 0f)
        assertEquals(40f, pages[0].columns[1].height, 0f)
        assertEquals(NovelPageStart(0, 0), pages[0].start)
    }

    @Test
    fun emptyOrInvalidInputsReturnEmptyPages() {
        val measurer = FixedLineMeasurer(charsPerLine = 10, lineHeight = 20f)
        assertTrue(
            NovelPaginationCore
                .paginate(
                    paragraphs = emptyList(),
                    measurer = measurer,
                    columnWidthPx = 100,
                    columnHeightPx = 100,
                    columns = 1,
                    paragraphSpacingPx = 0f,
                    indent = false,
                ).isEmpty(),
        )
        assertTrue(
            NovelPaginationCore
                .paginate(
                    paragraphs = listOf("abc"),
                    measurer = measurer,
                    columnWidthPx = 0,
                    columnHeightPx = 100,
                    columns = 1,
                    paragraphSpacingPx = 0f,
                    indent = false,
                ).isEmpty(),
        )
    }

    @Test
    fun columnCountRequiresWidthHeightAndCharacters() {
        assertEquals(1, novelColumnCount(dualColumn = false, widthDp = 1200f, heightDp = 800f, fontSize = 18))
        assertEquals(1, novelColumnCount(dualColumn = true, widthDp = 1200f, heightDp = 479f, fontSize = 18))
        assertEquals(1, novelColumnCount(dualColumn = true, widthDp = 600f, heightDp = 500f, fontSize = 18))
        assertEquals(1, novelColumnCount(dualColumn = true, widthDp = 900f, heightDp = 500f, fontSize = 18))
        assertEquals(2, novelColumnCount(dualColumn = true, widthDp = 932f, heightDp = 500f, fontSize = 18))
        assertEquals(2, novelColumnCount(dualColumn = true, widthDp = 1000f, heightDp = 480f, fontSize = 18))
        assertEquals(1, novelColumnCount(dualColumn = true, widthDp = 1000f, heightDp = 500f, fontSize = 30))
    }
}
