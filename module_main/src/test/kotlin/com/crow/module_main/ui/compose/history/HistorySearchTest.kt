package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private data class CloudSearchItem(
    val book: String?,
    val chapter: String?,
)

class HistorySearchTest {
    @Test
    fun searchQueryTrimsWhitespace() {
        assertEquals("星海", historySearchQuery("  星海 \t"))
        assertEquals("", historySearchQuery("   "))
    }

    @Test
    fun localSearchMatchesBookAndReadChapterAndKeepsOrder() {
        val items =
            listOf(
                LocalHistoryItem(
                    mUuid = "c1",
                    mName = "星海纪行",
                    mChapterName = "第 12 话",
                    mPage = 3,
                    mUpdatedAt = 20L,
                    mAccount = "acc-a",
                ),
                LocalHistoryItem(
                    mUuid = "c2",
                    mName = "River Notes",
                    mChapterName = "Chapter 100",
                    mPage = 5,
                    mUpdatedAt = 10L,
                    mAccount = "acc-a",
                ),
                LocalHistoryItem(
                    mUuid = "c3",
                    mName = "晨光手记",
                    mChapterName = "Chapter 100",
                    mPage = 1,
                    mUpdatedAt = 30L,
                    mAccount = "acc-b",
                ),
            )

        assertEquals(
            listOf("c1"),
            filterLocalHistoryNormalized(items, historySearchQuery("  星海 ")).map { it.mUuid },
        )
        assertEquals(
            listOf("c2"),
            filterLocalHistoryNormalized(
                items,
                historySearchQuery("chapter 100"),
                "acc-a",
            ).map { it.mUuid },
        )
        assertEquals(
            listOf("c1"),
            filterLocalHistoryNormalized(
                items,
                historySearchQuery("12 话"),
                "acc-a",
            ).map { it.mUuid },
        )
        assertEquals(
            listOf("c1", "c2"),
            filterLocalHistoryNormalized(
                items,
                historySearchQuery("   "),
                "acc-a",
            ).map { it.mUuid },
        )
        assertEquals(
            emptyList<String>(),
            filterLocalHistoryNormalized(
                items,
                historySearchQuery("不存在"),
                "acc-a",
            ).map { it.mUuid },
        )
        assertEquals(3, items.size)
    }

    @Test
    fun cloudSearchMatchesBookAndChapterFieldsOnly() {
        val items =
            listOf(
                CloudSearchItem("Starlight Notes", "Read Chapter"),
                CloudSearchItem("River Novel", null),
                CloudSearchItem(null, "第 8 章"),
            )
        val cache =
            HistoryCloudSearchCache(
                items = items,
                nameOf = { it.book },
                chapterOf = { it.chapter },
                decodeChapter = { raw -> raw },
            )

        assertEquals(
            listOf(0),
            cache.filter(historySearchQuery("  starlight ")).map { items.indexOf(it) },
        )
        assertEquals(
            listOf(0),
            cache.filter(historySearchQuery("read chapter")).map { items.indexOf(it) },
        )
        assertEquals(
            listOf(2),
            cache.filter(historySearchQuery("第 8 章")).map { items.indexOf(it) },
        )
        assertEquals(
            items,
            cache.filter(historySearchQuery("  ")),
        )
        assertTrue(cache.filter(historySearchQuery("missing")).isEmpty())
    }

    @Test
    fun localSearchAcceptsNormalizedQueryWithoutRetrimming() {
        val items =
            listOf(
                LocalHistoryItem(
                    mUuid = "c1",
                    mName = "星海纪行",
                    mChapterName = "第 12 话",
                    mPage = 3,
                    mUpdatedAt = 20L,
                    mAccount = "acc-a",
                ),
                LocalHistoryItem(
                    mUuid = "c2",
                    mName = "River Notes",
                    mChapterName = "Chapter 100",
                    mPage = 5,
                    mUpdatedAt = 10L,
                    mAccount = "acc-b",
                ),
                LocalHistoryItem(
                    mUuid = "c3",
                    mName = "星海纪行",
                    mChapterName = "第 12 话",
                    mPage = 7,
                    mUpdatedAt = 15L,
                    mAccount = "acc-b",
                ),
            )

        assertEquals(
            listOf("c1"),
            filterLocalHistoryNormalized(items, "星海", account = "acc-a").map { it.mUuid },
        )
        assertEquals(
            listOf("c3"),
            filterLocalHistoryNormalized(items, "星海", account = "acc-b").map { it.mUuid },
        )
        assertEquals(
            listOf("c1"),
            filterLocalHistoryNormalized(items, "", account = "acc-a").map { it.mUuid },
        )
        assertEquals(3, items.size)
    }

    @Test
    fun cloudSearchCacheDecodesChapterOnlyWhenNeededAndReusesSnapshot() {
        val items = listOf(CloudSearchItem("Starlight Notes", "Ã©"))
        val decoded = mutableListOf<String>()
        val cache =
            HistoryCloudSearchCache(
                items = items,
                nameOf = { it.book },
                chapterOf = { it.chapter },
                decodeChapter = { raw ->
                    decoded += raw
                    "第 1 章"
                },
            )

        assertEquals(items, cache.filter(""))
        assertEquals(items, cache.filter("starlight"))
        assertEquals(items, cache.filter("Ã©"))
        assertTrue(decoded.isEmpty())

        assertEquals(items, cache.filter("第 1 章"))
        assertEquals(listOf("Ã©"), decoded)
        assertEquals(items, cache.filter("第 1"))
        assertEquals(listOf("Ã©"), decoded)
        assertTrue(cache.filter("missing").isEmpty())
        assertEquals(listOf(CloudSearchItem("Starlight Notes", "Ã©")), items)
    }

    @Test
    fun cloudSearchCacheSkipsDecodingEmptyChapter() {
        val items =
            listOf(
                CloudSearchItem("Sample Work", ""),
                CloudSearchItem("Another Work", null),
            )
        val decoded = mutableListOf<String>()
        val cache =
            HistoryCloudSearchCache(
                items = items,
                nameOf = { it.book },
                chapterOf = { it.chapter },
                decodeChapter = { raw ->
                    decoded += raw
                    raw
                },
            )

        assertTrue(cache.filter("missing").isEmpty())
        assertTrue(decoded.isEmpty())
    }

    @Test
    fun cloudSearchCacheCachesEmptyDecodedChapterWithoutRepeatedDecode() {
        val items = listOf(CloudSearchItem("Sample Work", "encoded"))
        val decoded = mutableListOf<String>()
        val cache =
            HistoryCloudSearchCache(
                items = items,
                nameOf = { it.book },
                chapterOf = { it.chapter },
                decodeChapter = { raw ->
                    decoded += raw
                    ""
                },
            )

        assertTrue(cache.filter("missing").isEmpty())
        assertEquals(listOf("encoded"), decoded)
        assertTrue(cache.filter("other").isEmpty())
        assertEquals(listOf("encoded"), decoded)
    }
}
