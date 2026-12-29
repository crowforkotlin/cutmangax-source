package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryUndoTests {
    @Test
    fun filterVisibleLocalHistoryHidesOnlyTargetAccountTypeAndWork() {
        val target = item(uuid = "c1", name = "目标", account = "a1")
        val otherAccount = target.copy(mAccount = "a2")
        val otherWork = item(uuid = "c2", name = "其他", account = "a1")
        val comics = listOf(target, otherAccount, otherWork)
        val novels = listOf(item(uuid = "c1", name = "小说", account = "a1"))
        val key = localHistoryDeleteKey(target, novel = false)

        val visibleComics = filterVisibleLocalHistory(comics, novel = false, hiddenKey = key)

        assertEquals(listOf(otherAccount, otherWork), visibleComics)
        assertSame(novels, filterVisibleLocalHistory(novels, novel = true, hiddenKey = key))
        assertSame(comics, filterVisibleLocalHistory(comics, novel = false, hiddenKey = null))
    }

    @Test
    fun commitRequiresSameAccountAndUnchangedItem() {
        val original = item(uuid = "c1", page = 3, updatedAt = 100L, account = "a1")
        val snapshot = LocalHistorySnapshot(mComics = listOf(original), mNovels = emptyList())

        assertTrue(canCommitLocalHistoryDelete("a1", original, novel = false, snapshot = snapshot))
        assertFalse(canCommitLocalHistoryDelete("a2", original, novel = false, snapshot = snapshot))
        assertFalse(canCommitLocalHistoryDelete("a1", original, novel = true, snapshot = snapshot))
        assertFalse(canCommitLocalHistoryDelete("a1", original, novel = false, snapshot = null))

        val progressed = original.copy(mPage = 4, mUpdatedAt = 200L)
        val changed = LocalHistorySnapshot(mComics = listOf(progressed), mNovels = emptyList())
        assertFalse(canCommitLocalHistoryDelete("a1", original, novel = false, snapshot = changed))
        assertFalse(
            isLocalHistoryItemUnchanged(snapshot, original.copy(mChapterName = "下一章"), novel = false),
        )
    }

    @Test
    fun removeLocalHistoryItemOnlyTouchesTargetTypeAndReturnsNewSnapshot() {
        val comic = item(uuid = "c1", name = "漫画", account = "a1")
        val comicOtherAccount = comic.copy(mAccount = "a2")
        val novelSameUuid = item(uuid = "c1", name = "小说", account = "a1")
        val snapshot =
            LocalHistorySnapshot(
                mComics = listOf(comic, comicOtherAccount),
                mNovels = listOf(novelSameUuid),
            )

        val updated = snapshot.removeLocalHistoryItem(comic, novel = false)

        assertNotSame(snapshot, updated)
        assertEquals(listOf(comicOtherAccount), updated.mComics)
        assertEquals(listOf(novelSameUuid), updated.mNovels)
        assertEquals(2, snapshot.mComics.size)
        assertEquals(1, snapshot.mNovels.size)
    }

    @Test
    fun guestNovelPathsUseUnfilteredOriginalList() {
        val first = item(uuid = "n1", name = "甲", account = "", pathWord = "p1")
        val second = item(uuid = "n2", name = "乙", account = "", pathWord = "p2")
        val noPath = item(uuid = "n3", name = "丙", account = "", pathWord = null)
        val originalNovels = listOf(first, second, noPath)
        val key = localHistoryDeleteKey(first, novel = true)

        assertEquals(
            listOf(second, noPath),
            filterVisibleLocalHistory(originalNovels, novel = true, hiddenKey = key),
        )
        assertEquals(listOf("p1", "p2"), guestNovelPaths("", originalNovels))
        assertTrue(guestNovelPaths("a1", originalNovels).isEmpty())
    }

    private fun item(
        uuid: String,
        name: String = "书",
        account: String = "a1",
        chapter: String = "",
        page: Int = 0,
        updatedAt: Long = 1L,
        pathWord: String? = null,
    ): LocalHistoryItem =
        LocalHistoryItem(
            mUuid = uuid,
            mName = name,
            mChapterName = chapter,
            mPage = page,
            mUpdatedAt = updatedAt,
            mPathWord = pathWord,
            mAccount = account,
        )
}
