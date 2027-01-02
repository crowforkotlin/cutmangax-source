package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfFilterTest {
    @Test
    fun switchingFiltersKeepsTheVisibleBookOrItsNextMatch() {
        val loaded = (100 until 110).toList()
        val reading = listOf(101, 103, 105, 107, 109)
        val grouped = listOf(100, 103, 106, 109)
        val tagged = listOf(100, 104, 108)
        val anchor = BookshelfFilterAnchor(reading, "reading")

        // 同一本书同时命中时保留它，未命中时选择原顺序中的下一项。
        assertEquals(1, anchor.update(1, 100, loaded, grouped, "group"))
        assertEquals(1, anchor.update(1, 100, loaded, tagged, "tag"))
        assertEquals(108, anchor.update(2, 100, loaded, null, null))
        assertEquals(4, anchor.update(109, 100, loaded, reading, "reading"))
    }

    @Test
    fun emptyFilterKeepsTheOriginalWindowAcrossOtherFiltersAndClear() {
        val loaded = (100 until 110).toList()
        val anchor = BookshelfFilterAnchor<Int>(null)
        assertEquals(1, anchor.update(105, 100, loaded, listOf(101, 105, 108), "reading"))
        assertNull(anchor.update(1, 100, loaded, emptyList(), "group"))
        assertEquals(1, anchor.update(0, 100, loaded, listOf(102, 106, 109), "tag"))
        assertNull(anchor.update(1, 100, loaded, emptyList(), "group"))
        assertEquals(106, anchor.update(0, 100, loaded, null, null))
    }

    @Test
    fun firstDownloadScanResolvesTheOriginalAnchorOnlyOnce() {
        val loaded = (100 until 110).toList()
        val anchor = BookshelfFilterAnchor<Int>(null)
        assertNull(anchor.update(105, 100, loaded, emptyList(), "downloaded", filterPending = true))
        assertNull(anchor.update(0, 100, loaded, emptyList(), "downloaded", filterPending = true))
        assertEquals(2, anchor.update(0, 100, loaded, listOf(100, 104, 107), "downloaded"))
        assertNull(anchor.update(0, 100, loaded, listOf(100, 103, 104, 107), "downloaded"))
    }

    @Test
    fun contentRefreshWithUnchangedFilterDoesNotMoveTheGrid() {
        val anchor = BookshelfFilterAnchor(listOf(101, 105), "reading")
        assertNull(anchor.update(1, 100, (100 until 110).toList(), listOf(101, 105, 108), "reading"))
        assertNull(anchor.update(1, 100, (100 until 110).toList(), listOf(105, 108), "reading"))
    }

    @Test
    fun deepFilteringMapsTheVisibleBookToAndFromTheLoadedWindow() {
        val loaded = (10000 until 10020).toList()
        val matches = listOf(10001, 10005, 10008, 10018)
        val anchor = BookshelfFilterAnchor<Int>(null)
        assertEquals(2, anchor.update(10008, 10000, loaded, matches))
        assertNull(anchor.update(2, 10000, loaded, matches))
        assertEquals(10018, anchor.update(3, 10000, loaded, null))
        assertNull(anchor.update(10018, 10000, loaded, null))
    }

    @Test
    fun hiddenBookFallsForwardAndClearingAccountsForPrependedPages() {
        val anchor = BookshelfFilterAnchor<Int>(null)
        val loaded = (10000 until 10020).toList()
        val matches = listOf(10002, 10014)
        assertEquals(1, anchor.update(10007, 10000, loaded, matches))
        assertEquals(10014, anchor.update(1, 9980, (9980 until 10020).toList(), null))
        assertEquals(1, anchor.update(10019, 10000, loaded, matches))
    }

    @Test
    fun clearingEmptyOrStaleFiltersStaysInsideTheLoadedWindow() {
        val anchor = BookshelfFilterAnchor<Int>(null)
        val loaded = (10000 until 10020).toList()
        assertNull(anchor.update(10012, 10000, loaded, emptyList()))
        assertEquals(10012, anchor.update(0, 10000, loaded, null))
        assertEquals(0, anchor.update(10000, 10000, loaded, listOf(10001)))
        assertEquals(9999, anchor.update(0, 9980, (9980 until 10000).toList(), null))
    }

    @Test
    fun classifyWithoutRecordAsUnread() {
        val item = item(latest = "第1话")
        assertEquals(BookshelfReadState.UNREAD, classifyBookshelfReadState(item, emptyMap()))
        assertEquals(BookshelfReadState.UNREAD, classifyBookshelfReadState(item, mapOf("1:uuid" to "")))
    }

    @Test
    fun localRecordHasPriorityOverRemoteRecord() {
        val item = item(remoteRead = "第2话", latest = "第3话")
        val localRead = mapOf("1:uuid" to "第3话")
        assertEquals(BookshelfReadState.CAUGHT_UP, classifyBookshelfReadState(item, localRead))
    }

    @Test
    fun localRecordDiffersFromLatestAsUpdate() {
        val item = item(remoteRead = "第3话", latest = "第3话")
        val localRead = mapOf("1:uuid" to "第2话")
        assertEquals(BookshelfReadState.HAS_UPDATE, classifyBookshelfReadState(item, localRead))
    }

    @Test
    fun emptyLocalRecordFallsBackToRemoteRecord() {
        val item = item(remoteRead = "第2话", latest = "第2话")
        val localRead = mapOf("1:uuid" to "")
        val blankLocalRead = mapOf("1:uuid" to "   ")
        assertEquals(BookshelfReadState.CAUGHT_UP, classifyBookshelfReadState(item, localRead))
        assertEquals(BookshelfReadState.CAUGHT_UP, classifyBookshelfReadState(item, blankLocalRead))
    }

    @Test
    fun caughtUpRequiresNonEmptyLatestAndSameName() {
        val equal = item(remoteRead = "第2话", latest = "第2话")
        val emptyLatest = item(remoteRead = "第2话", latest = "")
        assertEquals(BookshelfReadState.CAUGHT_UP, classifyBookshelfReadState(equal, emptyMap()))
        assertEquals(BookshelfReadState.READ, classifyBookshelfReadState(emptyLatest, emptyMap()))
    }

    @Test
    fun updateMatchesBadgeAndRequiresLogin() {
        val item = item(remoteRead = "第2话", latest = "第3话")
        assertEquals(BookshelfReadState.HAS_UPDATE, classifyBookshelfReadState(item, emptyMap(), loggedIn = true))
        assertEquals(BookshelfReadState.READ, classifyBookshelfReadState(item, emptyMap(), loggedIn = false))
        assertTrue(showUpdateBadge(true, "第3话", "第2话"))
        assertFalse(showUpdateBadge(false, "第3话", "第2话"))
        assertFalse(showUpdateBadge(true, "", "第2话"))
        assertFalse(showUpdateBadge(true, "第3话", ""))
        assertFalse(showUpdateBadge(true, "第3话", "第3话"))
    }

    @Test
    fun recordKeyUsesItemComicFlagAndUuid() {
        assertEquals("1:uuid", bookshelfReadRecordKey(item(isComic = true)))
        assertEquals("2:uuid", bookshelfReadRecordKey(item(isComic = false)))
        assertEquals("2:uuid", bookshelfReadRecordKey(item(isComic = null)))
        assertNull(bookshelfReadRecordKey(item(uuid = null)))
        assertNull(bookshelfReadRecordKey(item(uuid = "")))
        assertNull(bookshelfReadRecordKey(item(uuid = "   ")))

        val novel = item(uuid = "uuid", isComic = false, latest = "第2话")
        val wrongTabKey = mapOf("1:uuid" to "第2话")
        assertEquals(BookshelfReadState.UNREAD, classifyBookshelfReadState(novel, wrongTabKey))
    }

    @Test
    fun blankOrNullUuidIgnoresForgedLocalKeyAndFallsBackToRemote() {
        val forgedKeys = listOf("1:null", "2:null", "1:", "2:", "1:   ", "2:   ", "")
        val forgedLocalRead = forgedKeys.associateWith { "第3话" }
        val nullUuid = item(uuid = null, remoteRead = "第2话", latest = "第3话", isComic = true)
        val blankUuid = item(uuid = "   ", remoteRead = "第2话", latest = "第3话", isComic = true)

        assertNull(bookshelfReadRecordKey(nullUuid))
        assertNull(bookshelfReadRecordKey(blankUuid))
        assertEquals("第2话", bookshelfReadName(nullUuid, forgedLocalRead))
        assertEquals("第2话", bookshelfReadName(blankUuid, forgedLocalRead))
        assertEquals(
            BookshelfReadState.HAS_UPDATE,
            classifyBookshelfReadState(nullUuid, forgedLocalRead),
        )
        assertEquals(
            BookshelfReadState.HAS_UPDATE,
            classifyBookshelfReadState(blankUuid, forgedLocalRead),
        )
    }

    @Test
    fun filterMatchingCoversReadOverlap() {
        BookshelfFilter.values().forEach { filter ->
            val shouldMatch = filter == BookshelfFilter.ALL || filter == BookshelfFilter.UNREAD
            assertTrue(filter.matches(BookshelfReadState.UNREAD) == shouldMatch)
        }
        assertTrue(BookshelfFilter.READ.matches(BookshelfReadState.READ))
        assertTrue(BookshelfFilter.READ.matches(BookshelfReadState.CAUGHT_UP))
        assertTrue(BookshelfFilter.READ.matches(BookshelfReadState.HAS_UPDATE))
        assertFalse(BookshelfFilter.READ.matches(BookshelfReadState.UNREAD))
        assertTrue(BookshelfFilter.CAUGHT_UP.matches(BookshelfReadState.CAUGHT_UP))
        assertFalse(BookshelfFilter.CAUGHT_UP.matches(BookshelfReadState.HAS_UPDATE))
        assertTrue(BookshelfFilter.HAS_UPDATE.matches(BookshelfReadState.HAS_UPDATE))
        assertFalse(BookshelfFilter.HAS_UPDATE.matches(BookshelfReadState.READ))
    }

    @Test
    fun downloadedFilterDoesNotMatchReadStates() {
        BookshelfReadState.values().forEach { state ->
            assertFalse(BookshelfFilter.DOWNLOADED.matches(state))
        }
    }

    @Test
    fun readingFilterMatchesOnlyReadAndUpdateStates() {
        assertFalse(BookshelfFilter.READING.matches(BookshelfReadState.UNREAD))
        assertTrue(BookshelfFilter.READING.matches(BookshelfReadState.READ))
        assertFalse(BookshelfFilter.READING.matches(BookshelfReadState.CAUGHT_UP))
        assertTrue(BookshelfFilter.READING.matches(BookshelfReadState.HAS_UPDATE))
    }

    @Test
    fun filterEnumKeepsExistingNamesAndOrderForPersistence() {
        assertEquals(
            listOf("ALL", "UNREAD", "READ", "CAUGHT_UP", "HAS_UPDATE", "DOWNLOADED", "READING"),
            BookshelfFilter.values().map { it.name },
        )
    }

    @Test
    fun downloadKeyUsesUuidForComicAndPathwordForNovel() {
        val comic = item(uuid = "comic-uuid", pathword = "comic-path")
        val novel = item(uuid = "novel-uuid", pathword = "novel-path", isComic = false)

        assertEquals("comic-uuid", bookshelfDownloadKey(comic, isComic = true))
        assertEquals("novel-path", bookshelfDownloadKey(novel, isComic = false))
    }

    @Test
    fun downloadKeySkipsBlankValuesAndKeepsOriginalText() {
        assertNull(bookshelfDownloadKey(item(uuid = null), isComic = true))
        assertNull(bookshelfDownloadKey(item(uuid = ""), isComic = true))
        assertNull(bookshelfDownloadKey(item(uuid = "   "), isComic = true))
        assertNull(bookshelfDownloadKey(item(pathword = null, isComic = false), isComic = false))
        assertNull(bookshelfDownloadKey(item(pathword = ""), isComic = false))
        assertNull(bookshelfDownloadKey(item(pathword = " \t "), isComic = false))
        assertEquals(" comic ", bookshelfDownloadKey(item(uuid = " comic "), isComic = true))
        assertEquals(" path ", bookshelfDownloadKey(item(pathword = " path "), isComic = false))
    }

    @Test
    fun downloadCandidatesDeduplicateLoadedKeysByType() {
        val comics =
            listOf(
                item(uuid = "u1", pathword = "p1"),
                item(uuid = "u1", pathword = "p2"),
                item(uuid = "  "),
                item(uuid = null),
                item(uuid = "u2"),
            )
        assertEquals(setOf("u1", "u2"), bookshelfDownloadCandidates(comics, isComic = true))

        val novels =
            listOf(
                item(pathword = "p1"),
                item(pathword = "p1"),
                item(pathword = ""),
                item(pathword = null),
                item(pathword = "p2"),
            )
        assertEquals(listOf("p1", "p2"), bookshelfDownloadCandidates(novels, isComic = false).toList())
    }

    @Test
    fun filterDownloadedItemsMatchesOriginalKeysAndExcludesOthers() {
        val comics =
            listOf(
                item(uuid = "u1", pathword = "p2", name = "漫画一"),
                item(uuid = "u2", pathword = "p1", name = "漫画二"),
                item(uuid = "   ", name = "空白键"),
            )
        assertEquals(
            listOf("漫画二"),
            filterDownloadedBookshelfItems(comics, isComic = true, downloadedKeys = setOf("u2", "missing"))
                .map { it.mName },
        )
        assertTrue(filterDownloadedBookshelfItems(comics, isComic = true, downloadedKeys = emptySet()).isEmpty())

        val novels = listOf(item(uuid = "u1", pathword = "p1", name = "小说一"))
        assertTrue(filterDownloadedBookshelfItems(novels, isComic = false, downloadedKeys = setOf("u1")).isEmpty())
        assertEquals(
            listOf("小说一"),
            filterDownloadedBookshelfItems(novels, isComic = false, downloadedKeys = setOf("p1"))
                .map { it.mName },
        )
    }

    @Test
    fun loadedIndexBoundariesAccountForPlaceholders() {
        assertNull(lastLoadedItemIndex(placeholdersBefore = 0, loadedItemCount = 0, totalItemCount = 0))
        assertNull(lastLoadedItemIndex(placeholdersBefore = -1, loadedItemCount = 2, totalItemCount = 5))
        assertNull(lastLoadedItemIndex(placeholdersBefore = 0, loadedItemCount = 2, totalItemCount = -1))
        assertNull(lastLoadedItemIndex(placeholdersBefore = 4, loadedItemCount = 3, totalItemCount = 5))
        assertEquals(4, lastLoadedItemIndex(placeholdersBefore = 3, loadedItemCount = 2, totalItemCount = 10) ?: -1)
        assertEquals(1, lastLoadedItemIndex(placeholdersBefore = 0, loadedItemCount = 2, totalItemCount = 2) ?: -1)

        assertNull(firstLoadedItemIndex(placeholdersBefore = 0, loadedItemCount = 2, totalItemCount = 2))
        assertNull(firstLoadedItemIndex(placeholdersBefore = -2, loadedItemCount = 2, totalItemCount = 10))
        assertNull(firstLoadedItemIndex(placeholdersBefore = 3, loadedItemCount = 0, totalItemCount = 10))
        assertNull(firstLoadedItemIndex(placeholdersBefore = 5, loadedItemCount = 2, totalItemCount = 5))
        assertEquals(3, firstLoadedItemIndex(placeholdersBefore = 3, loadedItemCount = 2, totalItemCount = 10) ?: -1)
    }

    private fun item(
        uuid: String? = "uuid",
        pathword: String? = null,
        name: String? = null,
        remoteRead: String? = null,
        latest: String? = null,
        isComic: Boolean? = true,
    ): MangaAdapterBean =
        MangaAdapterBean(
            mUuid = uuid,
            mPathword = pathword,
            mName = name,
            mLastBrowerName = remoteRead,
            mLastChapterName = latest,
            mIsComic = isComic,
        )
}
