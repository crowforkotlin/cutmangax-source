package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfFilterTest {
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
        remoteRead: String? = null,
        latest: String? = null,
        isComic: Boolean? = true,
    ): MangaAdapterBean =
        MangaAdapterBean(
            mUuid = uuid,
            mLastBrowerName = remoteRead,
            mLastChapterName = latest,
            mIsComic = isComic,
        )
}
