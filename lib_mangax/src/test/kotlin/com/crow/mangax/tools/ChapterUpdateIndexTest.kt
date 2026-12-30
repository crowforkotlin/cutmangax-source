package com.crow.mangax.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterUpdateIndexTest {
    @Test
    fun revisionIncrementsOnlyWhenStoredContentChanges() {
        val pathword = "test-revision-book"
        val before = ChapterUpdateIndex.revision
        assertTrue(recordComic(pathword, listOf("第1话", "第2话", "第3话")))
        val recorded = ChapterUpdateIndex.revision
        assertEquals(before + 1, recorded)

        assertTrue(recordComic(pathword, listOf("第1话", "第2话", "第3话")))
        assertEquals(recorded, ChapterUpdateIndex.revision)

        assertTrue(recordComic(pathword, listOf("第1话", "第2话", "番外")))
        assertEquals(recorded + 1, ChapterUpdateIndex.revision)
    }

    @Test
    fun extraChapterCanBeLatestWithoutLookingLikeReversedCatalog() {
        val pathword = "test-extra-book"
        assertTrue(recordComic(pathword, listOf("第1话", "第2话", "番外")))
        assertEquals(1, ChapterUpdateIndex.count(true, pathword, "番外", "第2话"))
        assertEquals(2, ChapterUpdateIndex.count(true, pathword, "番外", "第1话"))
        assertNull(ChapterUpdateIndex.count(true, pathword, "第2话", "第1话"))
    }

    @Test
    fun duplicateTitlesRejectWholePageWithoutReplacingRecord() {
        val pathword = "test-duplicate-book"
        assertTrue(recordComic(pathword, listOf("第1话", "第2话")))
        val revision = ChapterUpdateIndex.revision
        assertFalse(recordComic(pathword, listOf("第1话", "第1话")))
        assertEquals(revision, ChapterUpdateIndex.revision)
        assertEquals(1, ChapterUpdateIndex.count(true, pathword, "第2话", "第1话"))
    }

    @Test
    fun totalThousandWithSmallLastPageIsRecorded() {
        val pathword = "test-thousand-book"
        val titles = (901..1000).map { "第${it}话" }
        assertTrue(recordComic(pathword, titles, offset = 900, total = 1000))
        assertEquals(9, ChapterUpdateIndex.count(true, pathword, "第1000话", "第991话"))
        assertEquals(99, ChapterUpdateIndex.count(true, pathword, "第1000话", "第901话"))
    }

    @Test
    fun countRequiresLatestToBeLastAndReadBeforeIt() {
        val pathword = "test-latest-position-book"
        assertTrue(recordComic(pathword, listOf("第1话", "第2话", "第3话")))
        assertNull(ChapterUpdateIndex.count(true, pathword, "第2话", "第1话"))
        assertNull(ChapterUpdateIndex.count(true, pathword, "第3话", "第3话"))
        assertNull(ChapterUpdateIndex.count(true, pathword, "第3话", "不存在"))
        assertEquals(2, ChapterUpdateIndex.count(true, pathword, "第3话", "第1话"))
    }

    @Test
    fun mutatingOriginalListDoesNotChangeStoredIndex() {
        val pathword = "test-copy-book"
        val source = mutableListOf("第1话", "第2话", "第3话")
        assertTrue(recordComic(pathword, source))
        val revision = ChapterUpdateIndex.revision
        source[0] = "第9话"
        source.removeAt(source.lastIndex)
        source.add("第4话")
        assertEquals(2, ChapterUpdateIndex.count(true, pathword, "第3话", "第1话"))
        assertEquals(revision, ChapterUpdateIndex.revision)
    }

    @Test
    fun onlyMostRecentSixteenBooksAreKept() {
        val prefix = "test-capacity-book-"
        val titles = listOf("第1话", "第2话", "第3话")
        val before = ChapterUpdateIndex.revision
        for (index in 0 until 17) {
            assertTrue(recordComic("$prefix$index", titles))
        }
        assertEquals(before + 17, ChapterUpdateIndex.revision)
        assertNull(ChapterUpdateIndex.count(true, "${prefix}0", "第3话", "第1话"))
        assertEquals(2, ChapterUpdateIndex.count(true, "${prefix}1", "第3话", "第1话"))
        assertEquals(2, ChapterUpdateIndex.count(true, "${prefix}16", "第3话", "第1话"))
    }

    @Test
    fun pageSizeLimitUsesCurrentPageItemsAndChecksTitleBounds() {
        val oversized = (1..257).map { "第${it}话" }
        assertFalse(ChapterUpdateIndex.record(true, "test-oversized-page", 0, 257, oversized) { it })
        val fullPage = (1..256).map { "第${it}话" }
        assertTrue(ChapterUpdateIndex.record(true, "test-full-page", 0, 256, fullPage) { it })
        assertEquals(1, ChapterUpdateIndex.count(true, "test-full-page", "第256话", "第255话"))
        assertFalse(recordComic("test-blank-title", listOf("第1话", " ")))
        assertFalse(recordComic("test-long-title", listOf("第1话", "长".repeat(257))))
        assertTrue(recordComic("test-max-title", listOf("第1话", "长".repeat(256))))
        assertEquals(1, ChapterUpdateIndex.count(true, "test-max-title", "长".repeat(256), "第1话"))
    }

    @Test
    fun rejectsInvalidBoundsMismatchedItemsAndReversedCatalog() {
        val titles = listOf("第1话", "第2话")
        assertFalse(recordComic("test-bad-offset", titles, offset = -1, total = 1))
        assertFalse(ChapterUpdateIndex.record(true, "test-null-total", 0, null, titles) { it })
        assertFalse(recordComic("test-not-last-page", titles, offset = 0, total = 3))
        assertFalse(recordComic("test-reversed-order", listOf("第3话", "第2话", "第1话")))
        assertNull(ChapterUpdateIndex.count(true, "test-reversed-order", "第3话", "第1话"))

        val chapters =
            listOf(
                FakeChapter("other-book", "第1话"),
                FakeChapter("comic-book", "第2话"),
            )
        assertFalse(
            ChapterUpdateIndex.record(false, "comic-book", 0, 2, chapters) { chapter ->
                chapter.name.takeIf { chapter.bookPathWord == "comic-book" }
            },
        )
        assertNull(ChapterUpdateIndex.count(false, "comic-book", "第2话", "第1话"))
        assertTrue(recordComic("test-comic-only", titles))
        assertNull(ChapterUpdateIndex.count(false, "test-comic-only", "第2话", "第1话"))
    }

    private fun recordComic(
        pathword: String,
        titles: List<String>,
        offset: Int = 0,
        total: Int = titles.size,
    ): Boolean =
        ChapterUpdateIndex.record(
            isComic = true,
            pathword = pathword,
            offset = offset,
            total = total,
            items = titles,
            name = { it },
        )

    private data class FakeChapter(
        val bookPathWord: String,
        val name: String,
    )
}
