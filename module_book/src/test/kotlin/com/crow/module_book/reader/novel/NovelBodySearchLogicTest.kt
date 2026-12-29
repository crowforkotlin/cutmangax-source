package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelBodySearchLogicTest {
    @Test
    fun findsCaseInsensitiveLiteralMatchesByChapterParagraphAndUtf16Offset() {
        val result =
            searchNovelBody(
                chapterNames = listOf("第一章", "第二章"),
                chapterParagraphs =
                    listOf(
                        listOf("Hello world, hello Kotlin"),
                        listOf("a.b axb a.b", "末段HELLO"),
                    ),
                query = "hello",
            )
        assertFalse(result.truncated)
        assertEquals(3, result.hits.size)
        assertEquals(0, result.hits[0].chapterIndex)
        assertEquals("第一章", result.hits[0].chapterName)
        assertEquals(0, result.hits[0].paragraphIndex)
        assertEquals(0, result.hits[0].charOffset)
        assertEquals("Hello", result.hits[0].snippet.substring(0, result.hits[0].matchLength))
        assertEquals(0, result.hits[1].chapterIndex)
        assertEquals(0, result.hits[1].paragraphIndex)
        assertEquals(13, result.hits[1].charOffset)
        assertEquals(1, result.hits[2].chapterIndex)
        assertEquals(1, result.hits[2].paragraphIndex)
        assertEquals(2, result.hits[2].charOffset)

        val literal = searchNovelBody(listOf("章"), listOf(listOf("a.b axb a.b")), "a.b")
        assertEquals(2, literal.hits.size)
        assertEquals(0, literal.hits[0].charOffset)
        assertEquals(8, literal.hits[1].charOffset)
    }

    @Test
    fun countsUtf16OffsetsAndBuildsHighlightedSnippet() {
        val paragraph = "前缀".repeat(20) + "Needle" + "后缀".repeat(20)
        val result =
            searchNovelBody(
                chapterNames = listOf("章"),
                chapterParagraphs = listOf(listOf("😀A😀a", paragraph)),
                query = "needle",
            )
        assertEquals(1, result.hits.size)
        val hit = result.hits.single()
        assertEquals(40, hit.charOffset)
        assertTrue(hit.snippet.startsWith("…"))
        assertTrue(hit.snippet.endsWith("…"))
        assertEquals(
            "Needle",
            hit.snippet.substring(hit.highlightStart, hit.highlightStart + hit.highlightLength),
        )

        val surrogate = searchNovelBody(listOf("章"), listOf(listOf("😀A😀a")), "a")
        assertEquals(listOf(2, 5), surrogate.hits.map { it.charOffset })
    }

    @Test
    fun limitsHitsAndMarksTruncation() {
        val result =
            searchNovelBody(
                chapterNames = listOf("章"),
                chapterParagraphs = listOf(listOf("ab".repeat(101))),
                query = "ab",
            )
        assertEquals(NOVEL_BODY_SEARCH_LIMIT, result.hits.size)
        assertTrue(result.truncated)

        val exact =
            searchNovelBody(
                chapterNames = listOf("章"),
                chapterParagraphs = listOf(listOf("ab".repeat(100))),
                query = "ab",
            )
        assertEquals(NOVEL_BODY_SEARCH_LIMIT, exact.hits.size)
        assertFalse(exact.truncated)
    }

    @Test
    fun blankQueryAndCancellationStopSearch() {
        val empty =
            searchNovelBody(
                chapterNames = listOf("章"),
                chapterParagraphs = listOf(listOf("正文")),
                query = "   ",
            )
        assertTrue(empty.hits.isEmpty())
        assertFalse(empty.truncated)

        var calls = 0
        val cancelled =
            searchNovelBody(
                chapterNames = listOf("一", "二"),
                chapterParagraphs = listOf(listOf("命中"), listOf("命中")),
                query = "命中",
                isActive = {
                    calls += 1
                    calls < 2
                },
            )
        assertTrue(cancelled.hits.isEmpty())
    }
}
