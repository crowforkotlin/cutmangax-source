package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressConflictPolicyTest {
    @Test
    fun missingOnlyProtectsAllExistingRecordsAndRestoresSelectionsWhenDisabled() {
        val key = ProgressKey(ProgressKind.NOVEL_POSITION, "account", "book", "volume")
        val category = ProgressKey(ProgressKind.COMIC_PAGE, "account", "comic")
        val selected =
            ProgressConflictPolicy(
                categories = mapOf(ProgressKind.COMIC_PAGE to ConflictChoice.BACKUP),
                exceptions = mapOf(key to ConflictChoice.BACKUP),
                reviewedTimes = mapOf(key to 10L, category to 10L),
            )
        val protected = selected.copy(onlyMissing = true)
        val missing = key.copy(detail = "missing-volume")
        for (item in listOf(key, category)) {
            assertEquals(ConflictChoice.LOCAL, protected.choice(item))
            assertFalse(protected.shouldWrite(item, 10L, 20L))
            assertFalse(protected.shouldWrite(item, null, 20L))
        }
        assertTrue(protected.shouldWrite(missing, null, 20L))
        assertFalse(protected.shouldWriteNovel(key, 10L, 20L))
        assertFalse(protected.shouldWriteNovel(key, null, 20L))
        assertTrue(protected.shouldWriteNovel(missing, null, 20L))
        val resumed = protected.copy(onlyMissing = false)
        assertEquals(selected, resumed)
        assertTrue(resumed.shouldWrite(key, 10L, 5L))
        assertTrue(resumed.shouldWrite(category, 10L, 5L))
    }

    private val chapter = ProgressKey(ProgressKind.CHAPTER, "a", "book", "1")
    private val page = ProgressKey(ProgressKind.COMIC_PAGE, "a", "comic")
    private val novel = ProgressKey(ProgressKind.NOVEL_POSITION, "a", "novel", "volume")

    @Test
    fun defaultAndLocalKeepTiesAndFillMissing() {
        val newest = ProgressConflictPolicy()
        for (key in listOf(chapter, page, novel)) {
            assertTrue(newest.shouldWrite(key, null, 0L))
            assertTrue(newest.shouldWrite(key, 10L, 11L))
            assertFalse(newest.shouldWrite(key, 10L, 10L))
            assertFalse(newest.shouldWrite(key, 10L, 9L))
            assertFalse(newest.shouldWrite(key, null, -1L))
            val local = ProgressConflictPolicy(default = ConflictChoice.LOCAL)
            assertTrue(local.shouldWrite(key, null, 0L))
            assertFalse(local.shouldWrite(key, 10L, 11L))
        }
    }

    @Test
    fun categoriesAndExactExceptionsCanRestoreOlderRecords() {
        val secondVolume = novel.copy(detail = "volume-2")
        val otherAccount = novel.copy(account = "b")
        val policy =
            ProgressConflictPolicy(
                categories = mapOf(ProgressKind.NOVEL_POSITION to ConflictChoice.BACKUP),
                exceptions = mapOf(secondVolume to ConflictChoice.LOCAL),
                reviewedTimes = mapOf(chapter to 20L, page to 20L, novel to 20L, secondVolume to 20L),
            )
        assertTrue(policy.shouldWrite(novel, 20L, 10L))
        assertFalse(policy.shouldWrite(secondVolume, 20L, 30L))
        assertFalse(policy.shouldWrite(otherAccount, 20L, 10L))
        assertFalse(policy.shouldWrite(chapter, 20L, 10L))
        assertFalse(policy.shouldWrite(page, 20L, 10L))
        assertFalse(policy.shouldWrite(novel, 25L, 10L))
        assertFalse(policy.shouldWrite(novel, 25L, 30L))
        assertFalse(policy.shouldWrite(novel, null, 10L))
        assertTrue(policy.shouldWrite(otherAccount, null, 10L))
        assertFalse(policy.shouldWrite(novel, 20L, -1L))
    }

    @Test
    fun keysIncludeAccountTypeAndVolume() {
        assertEquals(4, setOf(chapter, chapter.copy(account = "b"), chapter.copy(detail = "2"), page).size)
        assertEquals(3, setOf(novel, novel.copy(detail = "volume-2"), novel.copy(account = "b")).size)
    }

    @Test
    fun novelLegacyTimesRequireReviewedBackupChoice() {
        val newest = ProgressConflictPolicy()
        assertTrue(newest.shouldWriteNovel(novel, null, 10L))
        assertFalse(newest.shouldWriteNovel(novel, 0L, 10L))
        assertTrue(newest.shouldWriteNovel(novel, 1L, 10L))
        val explicit =
            ProgressConflictPolicy(
                exceptions = mapOf(novel to ConflictChoice.BACKUP),
                reviewedTimes = mapOf(novel to 0L),
            )
        assertTrue(explicit.shouldWriteNovel(novel, 0L, 0L))
        assertFalse(explicit.shouldWriteNovel(novel, 1L, 10L))
        assertFalse(explicit.shouldWriteNovel(novel, null, 10L))
        assertFalse(explicit.shouldWriteNovel(novel, 0L, -1L))
        assertFalse(explicit.shouldWriteNovel(novel.copy(account = "b"), 0L, 10L))
    }
}
