package com.crow.mangax.tools.download

import com.crow.mangax.tools.download.ComicDownloadStore.LocalChapter
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineCatalogTest {
    private fun chapter(
        id: String,
        name: String,
        group: String = "default",
    ) = LocalChapter(id, name, group, null, 10, "", "")

    @Test fun legacyTitlesUseNumericOrderAndNeighborsStayWithinGroup() {
        val entries =
            listOf(
                chapter("ten", "第10话"),
                chapter("two", "第2话"),
                chapter("extra", "第3话", "extra"),
                chapter("half", "第2.5话"),
            )
        val linked = ComicDownloadStore.linkChapters(entries, true)
        assertEquals(listOf("two", "half", "ten", "extra"), linked.map { it.id })
        assertEquals(listOf("", "two", "half", ""), linked.map { it.previous })
        assertEquals(listOf("half", "ten", "", ""), linked.map { it.next })
    }

    @Test fun missingKnownChapterStopsOfflineAndRemainsReachableOnline() {
        val entries =
            listOf(
                chapter("first", "第1话").copy(next = "second"),
                chapter("third", "第3话").copy(previous = "second"),
            )
        val offline = ComicDownloadStore.linkChapters(entries, true)
        assertEquals("", offline.first().next)
        assertEquals("", offline.last().previous)
        assertEquals("second", ComicDownloadStore.linkChapters(entries, false).first().next)
    }

    @Test fun savedOrderTakesPrecedenceOverTitle() {
        val entries =
            listOf(
                chapter("b", "1").copy(index = 2),
                chapter("a", "2").copy(index = 1),
            )
        assertEquals(listOf("a", "b"), ComicDownloadStore.linkChapters(entries, true).map { it.id })
    }
}
