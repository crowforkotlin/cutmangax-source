package com.crow.mangax.tools.download

import com.crow.mangax.tools.download.ComicDownloadStore.LocalChapter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineCatalogTest {
    @get:Rule val temp = TemporaryFolder()

    private fun cache(
        id: String,
        fields: String,
    ) {
        val folder = temp.newFolder(id)
        folder.resolve("0000.jpg").writeText("image")
        folder.resolve("pages.json").writeText(
            """{"total":1,"pages":[{"file":"0000.jpg"}],$fields}""",
        )
    }

    @Test fun partialLegacyDownloadUsesItsOwnGroupTotal() {
        temp.root.resolve("comic.json").writeText(
            """{"groups":{"default":{"count":12},"other":{"path_word":"special","count":3}}}""",
        )
        cache("five", """"chapter_index":4""")
        cache("extra", """"chapter_index":0,"group":"special"""")
        val entries = ComicDownloadStore.localCatalog(temp.root, true).associateBy { it.id }
        assertEquals(12, entries.getValue("five").chapterCount)
        assertEquals(4, entries.getValue("five").index)
        assertEquals("", entries.getValue("five").next)
        assertEquals(3, entries.getValue("extra").chapterCount)
    }

    @Test fun manifestTotalSurvivesMissingOrOlderBookDetails() {
        cache("five", """"chapter_index":4,"chapter_count":12""")
        cache("one", """"chapter_index":0""")
        for (details in listOf(null, "broken", """{"groups":{"default":{"count":3}}}""")) {
            if (details != null) temp.root.resolve("comic.json").writeText(details)
            assertEquals(listOf(12, 12), ComicDownloadStore.localCatalog(temp.root, true).map { it.chapterCount })
        }
    }

    @Test fun missingCountsUseKnownIndicesWithinEachGroup() {
        cache("five", """"chapter_index":4,"chapter_count":-1""")
        cache("extra", """"group":"special","chapter_index":-1""")
        val entries = ComicDownloadStore.localCatalog(temp.root, true).associateBy { it.id }
        assertEquals(5, entries.getValue("five").chapterCount)
        assertEquals(1, entries.getValue("extra").chapterCount)
        assertEquals(0, entries.getValue("extra").index)
    }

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
