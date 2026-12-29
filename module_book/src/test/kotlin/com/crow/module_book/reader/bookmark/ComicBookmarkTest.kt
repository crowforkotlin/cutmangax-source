package com.crow.module_book.reader.bookmark

import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.reader.mode.perComicReaderModeKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicBookmarkTest {
    private fun bookmark(
        chapterUuid: String = "chapter-1",
        chapterName: String = "第1话",
        page: Int = 2,
        createdAt: Long = 100L,
        nextUuid: String = "chapter-2",
        prevUuid: String = "chapter-0",
    ) = ComicBookmark(
        chapterUuid = chapterUuid,
        chapterName = chapterName,
        page = page,
        createdAt = createdAt,
        nextUuid = nextUuid,
        prevUuid = prevUuid,
    )

    @Test
    fun storageKeyIsolatesGuestAccountAndWork() {
        val guest = comicBookmarkStorageKey("", "uuid-1", "path-1")
        val user = comicBookmarkStorageKey("user-a", "uuid-1", "path-1")
        val otherUser = comicBookmarkStorageKey("user-b", "uuid-1", "path-1")
        val otherUuid = comicBookmarkStorageKey("user-a", "uuid-2", "path-1")
        val pathFallback = comicBookmarkStorageKey("user-a", "", "path-1")
        val pathAsUuid = comicBookmarkStorageKey("user-a", "path-1", "")

        assertNotNull(guest)
        assertTrue(guest!!.startsWith("$COMIC_BOOKMARK_KEY_PREFIX:"))
        assertNotEquals(guest, user)
        assertNotEquals(user, otherUser)
        assertNotEquals(user, otherUuid)
        assertNotEquals(pathFallback, pathAsUuid)
        assertNotEquals(guest, perComicReaderModeKey("", "uuid-1", "path-1"))
        assertNull(comicBookmarkStorageKey("user-a", "", ""))
    }

    @Test
    fun accountSnapshotRequiresReaderAccountToMatchPreferenceAccount() {
        val guest = ComicBookmarkAccountSnapshot("", "")
        assertTrue(guest.isMatched)
        assertTrue(guest.isSameMatchedAccount(ComicBookmarkAccountSnapshot("", "")))
        assertTrue(guest.isSameMatchedAccount(ComicBookmarkAccountSnapshot("", null)))
        assertTrue(ComicBookmarkAccountSnapshot("", null).isMatched)

        val matched = ComicBookmarkAccountSnapshot("user-a", "user-a")
        assertTrue(matched.isMatched)
        assertTrue(matched.isSameMatchedAccount(ComicBookmarkAccountSnapshot("user-a", "user-a")))
        assertTrue(!matched.isSameMatchedAccount(ComicBookmarkAccountSnapshot("user-b", "user-b")))

        assertTrue(!ComicBookmarkAccountSnapshot("user-a", "").isMatched)
        assertTrue(!ComicBookmarkAccountSnapshot("", "user-a").isMatched)
        assertTrue(!ComicBookmarkAccountSnapshot("user-a", null).isMatched)
    }

    @Test
    fun addRejectsDuplicateLocationAndPrependsNewest() {
        val existing = listOf(bookmark(chapterUuid = "c1", page = 2, createdAt = 10L))
        val duplicate = bookmark(chapterUuid = "c1", page = 2, createdAt = 20L)
        val duplicateResult = addComicBookmark(existing, duplicate)
        assertTrue(duplicateResult is ComicBookmarkAddResult.Duplicate)
        assertEquals(existing, (duplicateResult as ComicBookmarkAddResult.Duplicate).bookmarks)

        val next = bookmark(chapterUuid = "c1", page = 3, createdAt = 30L)
        val added = addComicBookmark(existing, next)
        assertTrue(added is ComicBookmarkAddResult.Added)
        assertEquals(listOf(next, existing.first()), (added as ComicBookmarkAddResult.Added).bookmarks)

        val otherChapter = bookmark(chapterUuid = "c2", page = 2, createdAt = 40L)
        val addedOther = addComicBookmark(existing, otherChapter)
        assertTrue(addedOther is ComicBookmarkAddResult.Added)
        assertEquals(listOf(otherChapter, existing.first()), (addedOther as ComicBookmarkAddResult.Added).bookmarks)

        assertTrue(addComicBookmark(existing, bookmark(chapterUuid = "", page = 1)) is ComicBookmarkAddResult.Invalid)
        assertTrue(addComicBookmark(existing, bookmark(chapterUuid = "c1", page = 0)) is ComicBookmarkAddResult.Invalid)
    }

    @Test
    fun removeMatchesOnlySameChapterAndPage() {
        val first = bookmark(chapterUuid = "c1", page = 2)
        val second = bookmark(chapterUuid = "c2", page = 2)
        val third = bookmark(chapterUuid = "c1", page = 3)
        val remaining = removeComicBookmark(listOf(first, second, third), first)
        assertEquals(listOf(second, third), remaining)
        assertEquals(listOf(second, third), removeComicBookmark(remaining, bookmark(chapterUuid = "c9", page = 9)))
    }

    @Test
    fun serializationRoundTripAndCorruptionDetection() {
        val bookmarks =
            listOf(
                bookmark(chapterUuid = "c1", page = 2, createdAt = 123L, nextUuid = "n1", prevUuid = "p1"),
                bookmark(chapterUuid = "c2", page = 7, createdAt = 456L, nextUuid = "", prevUuid = "p2"),
            )
        val encoded = encodeComicBookmarks(bookmarks)
        val decoded = decodeComicBookmarks(encoded)
        assertTrue(decoded is ComicBookmarkDecodeResult.Success)
        assertEquals(bookmarks, (decoded as ComicBookmarkDecodeResult.Success).bookmarks)

        assertEquals(ComicBookmarkDecodeResult.Empty, decodeComicBookmarks(null))
        assertEquals(ComicBookmarkDecodeResult.Empty, decodeComicBookmarks(""))
        assertEquals(ComicBookmarkDecodeResult.Empty, decodeComicBookmarks("   "))
        assertEquals(ComicBookmarkDecodeResult.Corrupted, decodeComicBookmarks("not-json"))
        assertEquals(ComicBookmarkDecodeResult.Corrupted, decodeComicBookmarks("""{"version":2,"bookmarks":[]}"""))
        assertEquals(
            ComicBookmarkDecodeResult.Corrupted,
            decodeComicBookmarks(
                """{"version":1,"bookmarks":[{"chapterUuid":"c1","chapterName":"n","page":0,"createdAt":1}]}""",
            ),
        )
        assertEquals(
            ComicBookmarkDecodeResult.Corrupted,
            decodeComicBookmarks(
                """
                {"version":1,"bookmarks":[
                  {"chapterUuid":"c1","chapterName":"n","page":1,"createdAt":1},
                  {"chapterUuid":"c1","chapterName":"n","page":1,"createdAt":2}
                ]}
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun sameChapterJumpValidatesChapterPageRangeAndSeek() {
        val target = bookmark(chapterUuid = "c1", page = 3)
        assertEquals(
            ComicBookmarkJumpPlan.SeekCurrent(3),
            planSameChapterComicBookmarkJump(target, "c1", 10, seekAvailable = true),
        )
        assertEquals(
            ComicBookmarkJumpPlan.InvalidLocation,
            planSameChapterComicBookmarkJump(target, "c2", 10, seekAvailable = true),
        )
        assertEquals(
            ComicBookmarkJumpPlan.InvalidLocation,
            planSameChapterComicBookmarkJump(target, "c1", 2, seekAvailable = true),
        )
        assertEquals(
            ComicBookmarkJumpPlan.PositionNotReady,
            planSameChapterComicBookmarkJump(target, "c1", 10, seekAvailable = false),
        )
        assertEquals(
            ComicBookmarkJumpPlan.PositionNotReady,
            planSameChapterComicBookmarkJump(target, "c1", null, seekAvailable = true),
        )
        assertEquals(
            ComicBookmarkJumpPlan.PositionNotReady,
            planSameChapterComicBookmarkJump(target, "c1", 0, seekAvailable = true),
        )
        assertEquals(
            ComicBookmarkJumpPlan.InvalidLocation,
            planSameChapterComicBookmarkJump(bookmark(chapterUuid = "", page = 1), "", 10, seekAvailable = true),
        )
    }

    @Test
    fun crossChapterJumpCopiesTargetAndPreservesOfflineFlag() {
        val info =
            ComicActivityInfo(
                mTitle = "作品",
                mSubTitle = "第1话",
                mPathword = "path-1",
                mComicUuid = "uuid-1",
                mChapterCurrentUuid = "c1",
                mChapterNextUuid = "n1",
                mChapterPrevUuid = "p1",
                offlineOnly = true,
            )
        val target = bookmark(chapterUuid = "c2", chapterName = "第2话", page = 5, nextUuid = "n2", prevUuid = "p2")
        val plan = planCrossChapterComicBookmarkJump(target, info, offlineLocalPageCount = 5)
        assertTrue(plan is ComicBookmarkJumpPlan.OpenChapter)
        plan as ComicBookmarkJumpPlan.OpenChapter
        assertEquals(5, plan.targetPage)
        assertEquals("作品", plan.info.mTitle)
        assertEquals("path-1", plan.info.mPathword)
        assertEquals("uuid-1", plan.info.mComicUuid)
        assertEquals("第2话", plan.info.mSubTitle)
        assertEquals("c2", plan.info.mChapterCurrentUuid)
        assertEquals("n2", plan.info.mChapterNextUuid)
        assertEquals("p2", plan.info.mChapterPrevUuid)
        assertTrue(plan.info.offlineOnly)

        assertEquals(
            ComicBookmarkJumpPlan.InvalidLocation,
            planCrossChapterComicBookmarkJump(target, info, offlineLocalPageCount = 4),
        )
        assertEquals(
            ComicBookmarkJumpPlan.InvalidLocation,
            planCrossChapterComicBookmarkJump(target, info, offlineLocalPageCount = null),
        )

        val online = info.copy(offlineOnly = false)
        val onlinePlan = planCrossChapterComicBookmarkJump(target, online, offlineLocalPageCount = null)
        assertTrue(onlinePlan is ComicBookmarkJumpPlan.OpenChapter)
        assertEquals(false, (onlinePlan as ComicBookmarkJumpPlan.OpenChapter).info.offlineOnly)
    }
}
