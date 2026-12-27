package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Test

class NovelPaginationTest {
    @Test fun longParagraphSpansMultiplePagesWithoutLosingItsOriginalOffset() {
        val lines = (0..3).map { NovelLine(it * 10f, 10f, it * 2, it * 2 + 2) }
        val paragraph = NovelBlock("abcdefgh", 0f, 40f, 0, lines)
        val last = NovelBlock("end", 42f, 10f, 1)
        val spans = listOf(0f to 20f, 20f to 40f, 40f to 52f)
        val pages = NovelPaginationCore.buildPages(listOf(paragraph, last), spans, 1)
        assertEquals(listOf(NovelPageStart(0, 0), NovelPageStart(0, 4), NovelPageStart(1, 0)), pages.map { it.start })
        assertEquals(1, NovelPaginationCore.pageIndexForLocation(pages, 0, 6))
        assertEquals(1, NovelPaginationCore.pageIndexForLocation(pages, 0, 4))
        assertEquals(2, NovelPaginationCore.pageIndexForLocation(pages, 1, 1))
        val wide = NovelPaginationCore.buildPages(listOf(paragraph, last), spans, 2)
        assertEquals(2, wide.size)
        assertEquals(0, NovelPaginationCore.pageIndexForLocation(wide, 0, 6))
        assertEquals(
            listOf(last),
            wide
                .last()
                .columns
                .single()
                .blocks,
        )
    }
}
