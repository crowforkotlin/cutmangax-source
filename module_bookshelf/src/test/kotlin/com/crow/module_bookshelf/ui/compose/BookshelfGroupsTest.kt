package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfGroupsTest {
    private val comic = "comic:uuid:one"
    private val novel = "novel:uuid:one"

    @Test
    fun identitySeparatesTypesAndFallbacks() {
        val item = MangaAdapterBean(mUuid = "one", mPathword = "path", mIsComic = true)
        assertEquals(comic, bookshelfLocalKey(item))
        assertEquals(novel, bookshelfLocalKey(item.copy(mIsComic = false)))
        assertEquals("comic:path:one", bookshelfLocalKey(item.copy(mUuid = " ", mPathword = "one")))
        assertNull(bookshelfLocalKey(item.copy(mUuid = "", mPathword = " ")))
        assertNull(bookshelfLocalKey(item.copy(mIsComic = null)))
        assertNull(bookshelfLocalKey(item.copy(mUuid = "x".repeat(513))))
    }

    @Test
    fun createAssignRenameAndDeletePreserveOtherBooks() {
        val initial = BookshelfGroups()
        val created = changeBookshelfGroups(initial, BookshelfGroupChange.Create(" First ", setOf(comic, novel), "a"))
        assertEquals("First", created.groups.single().name)
        val second = changeBookshelfGroups(created, BookshelfGroupChange.Create("Second", setOf(comic), "b"))
        assertEquals(mapOf(comic to "b", novel to "a"), second.assignments)
        val renamed = changeBookshelfGroups(second, BookshelfGroupChange.Rename("b", "Renamed"))
        assertEquals("Renamed", renamed.groups.last().name)
        val deleted = changeBookshelfGroups(renamed, BookshelfGroupChange.Delete("a"))
        assertEquals(mapOf(comic to "b"), deleted.assignments)
        val removed = changeBookshelfGroups(deleted, BookshelfGroupChange.Assign(setOf(comic), null))
        assertTrue(removed.assignments.isEmpty())
        assertEquals(1, removed.groups.size)
        assertEquals(BookshelfGroups(), initial)
    }

    @Test
    fun selectionIntersectsOtherFiltersAndKeepsUnidentifiedUngrouped() {
        val groups = BookshelfGroups(listOf(BookshelfGroup("a", "A")), mapOf(comic to "a"))
        assertTrue(matchesBookshelfGroup(comic, BookshelfGroupSelection.All, groups))
        assertTrue(matchesBookshelfGroup(comic, BookshelfGroupSelection.Group("a"), groups))
        assertFalse(matchesBookshelfGroup(novel, BookshelfGroupSelection.Group("a"), groups))
        assertTrue(matchesBookshelfGroup(null, BookshelfGroupSelection.Ungrouped, groups))
        assertFalse(matchesBookshelfGroup(comic, BookshelfGroupSelection.Ungrouped, groups))
        val items =
            listOf(
                MangaAdapterBean(mUuid = "one", mIsComic = true, mLastBrowerName = "read"),
                MangaAdapterBean(mUuid = "two", mIsComic = true),
            )
        val filtered =
            items.filter {
                BookshelfFilter.UNREAD.matches(classifyBookshelfReadState(it, emptyMap())) &&
                    matchesBookshelfGroup(bookshelfLocalKey(it), BookshelfGroupSelection.Group("a"), groups)
            }
        assertTrue(filtered.isEmpty())
    }

    @Test
    fun invalidChangesAndCorruptStorageAreRejected() {
        val groups = BookshelfGroups(listOf(BookshelfGroup("a", "A")))
        listOf(
            BookshelfGroupChange.Create("a", id = "b"),
            BookshelfGroupChange.Create("x".repeat(41), id = "b"),
            BookshelfGroupChange.Assign(setOf("bad"), "a"),
            BookshelfGroupChange.Assign(setOf(comic), "missing"),
            BookshelfGroupChange.Rename("a", " "),
        ).forEach { change -> assertTrue(runCatching { changeBookshelfGroups(groups, change) }.isFailure) }
        assertTrue(runCatching { decodeBookshelfGroups("{") }.isFailure)
        assertEquals(groups, decodeBookshelfGroups(encodeBookshelfGroups(groups)))
    }

    @Test
    fun decodingDropsDuplicatesAndOrphans() {
        val raw =
            """{"groups":[{"id":"a","name":"A"},{"id":"b","name":"a"},{"id":"a","name":"Other"}],""" +
                """"assignments":{"comic:uuid:one":"a","novel:uuid:one":"b","bad":"a"}}"""
        val groups = decodeBookshelfGroups(raw)
        assertEquals(listOf(BookshelfGroup("a", "A")), groups.groups)
        assertEquals(mapOf(comic to "a"), groups.assignments)
    }

    @Test
    fun storageKeysSeparateAccountsAndNamespaces() {
        val first = BookshelfAccountStorage.key("account-a", "groups_v1")
        assertEquals(first, BookshelfAccountStorage.key("account-a", "groups_v1"))
        assertFalse(first == BookshelfAccountStorage.key("account-b", "groups_v1"))
        assertFalse(first == BookshelfAccountStorage.key("account-a", "notes_v1"))
        assertTrue(runCatching { BookshelfAccountStorage.key(" ", "groups_v1") }.isFailure)
    }

    @Test
    fun deletedGroupRestoresPositionAndOnlyUnchangedAssignments() {
        val a = BookshelfGroup("a", "A")
        val b = BookshelfGroup("b", "B")
        val c = BookshelfGroup("c", "C")
        val before = BookshelfGroups(listOf(a, b, c), mapOf(comic to "b", novel to "b"))
        val change = BookshelfGroupChange.Delete("b")
        val undo = requireNotNull(captureBookshelfGroupUndo(before, change))
        val deleted = changeBookshelfGroups(before, change)
        assertEquals(before, restoreBookshelfGroupUndo(deleted, undo))
        val later = deleted.copy(assignments = mapOf(comic to "c"))
        val restored = restoreBookshelfGroupUndo(later, undo)
        assertEquals(listOf(a, b, c), restored.groups)
        assertEquals(mapOf(comic to "c", novel to "b"), restored.assignments)
        val duplicate = deleted.copy(groups = deleted.groups + BookshelfGroup("other", "b"))
        assertEquals(duplicate, restoreBookshelfGroupUndo(duplicate, undo))
    }

    @Test
    fun removalRestoresOnlyExistingGroupsAndUnassignedBooks() {
        val a = BookshelfGroup("a", "A")
        val b = BookshelfGroup("b", "B")
        val before = BookshelfGroups(listOf(a, b), mapOf(comic to "a", novel to "b"))
        val change = BookshelfGroupChange.Assign(setOf(comic, novel), null)
        val undo = requireNotNull(captureBookshelfGroupUndo(before, change))
        val removed = changeBookshelfGroups(before, change)
        assertEquals(before, restoreBookshelfGroupUndo(removed, undo))
        val later = removed.copy(groups = listOf(a), assignments = mapOf(comic to "a"))
        assertEquals(later, restoreBookshelfGroupUndo(later, undo))
        val renamed = removed.copy(groups = listOf(a.copy(name = "New"), b))
        assertEquals(mapOf(novel to "b"), restoreBookshelfGroupUndo(renamed, undo).assignments)
        assertNull(captureBookshelfGroupUndo(removed, change))
    }
}
