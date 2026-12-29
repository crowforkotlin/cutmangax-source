package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerConflictTest {
    private data class Record(
        val key: Any,
        val updatedAt: Long,
        val label: String,
    )

    @Test
    fun defaultStrategyWritesOnlyNewerAndKeepsLocalOnTie() {
        assertTrue(shouldWriteRestoredProgress(null, 0L, false))
        assertTrue(shouldWriteRestoredProgress(null, 100L, false))
        assertTrue(shouldWriteRestoredProgress(100L, 101L, false))
        assertTrue(shouldWriteRestoredProgress(0L, 1L, false))
        assertFalse(shouldWriteRestoredProgress(100L, 100L, false))
        assertFalse(shouldWriteRestoredProgress(100L, 99L, false))
        assertFalse(shouldWriteRestoredProgress(null, -1L, false))
    }

    @Test
    fun onlyMissingStrategyKeepsEveryExistingLocalRecord() {
        assertTrue(shouldWriteRestoredProgress(null, 0L, true))
        assertTrue(shouldWriteRestoredProgress(null, 999L, true))
        assertFalse(shouldWriteRestoredProgress(0L, 1L, true))
        assertFalse(shouldWriteRestoredProgress(100L, 101L, true))
        assertFalse(shouldWriteRestoredProgress(100L, 100L, true))
        assertFalse(shouldWriteRestoredProgress(null, -1L, true))
    }

    @Test
    fun duplicateKeyAlwaysUsesLatestValidRecord() {
        val older = Record("chapter-a", 100L, "older")
        val newer = Record("chapter-a", 200L, "newer")
        val invalid = Record("chapter-a", -1L, "invalid")

        assertEquals("newer", listOf(older, newer).newestByKey({ it.key }, { it.updatedAt }).single().label)
        assertEquals("newer", listOf(newer, older).newestByKey({ it.key }, { it.updatedAt }).single().label)
        assertEquals(
            "newer",
            listOf(invalid, older, newer).newestByKey({ it.key }, { it.updatedAt }).single().label,
        )
        assertTrue(listOf(invalid).newestByKey({ it.key }, { it.updatedAt }).isEmpty())
    }

    @Test
    fun duplicateKeyTieKeepsFirstRecord() {
        val first = Record("comic-a", 100L, "first")
        val second = Record("comic-a", 100L, "second")
        assertEquals(
            "first",
            listOf(first, second).newestByKey({ it.key }, { it.updatedAt }).single().label,
        )
    }

    @Test
    fun chapterComicAndNovelKeysKeepAccountsAndDimensionsIsolated() {
        val records =
            listOf(
                Record(Triple("account-a", 1, "book"), 100L, "chapter-a"),
                Record(Triple("account-b", 1, "book"), 200L, "chapter-b"),
                Record(Triple("account-a", 2, "book"), 300L, "chapter-other-type"),
                Record(Triple("account-a", 1, "book-2"), 400L, "chapter-other-book"),
                Record("account-a" to "comic", 500L, "comic-a"),
                Record("account-b" to "comic", 600L, "comic-b"),
                Record(Triple("account-a", "novel", "volume"), 700L, "novel-a"),
                Record(Triple("account-b", "novel", "volume"), 800L, "novel-b"),
                Record(Triple("account-a", "novel-2", "volume"), 900L, "novel-other-work"),
                Record(Triple("account-a", "novel", "volume-2"), 1000L, "novel-other-volume"),
            )
        val merged = records.newestByKey({ it.key }, { it.updatedAt })
        assertEquals(records.map { it.label }, merged.map { it.label })
    }

    @Test
    fun novelPositionsPreferNewestValidDuplicateAndKeepAccountsIsolated() {
        val older =
            NovelPositionBackup(
                account = "account-a",
                pathword = "novel",
                volumeId = "volume",
                chapterIndex = 1,
                index = 2,
                offset = 3,
                mode = 0,
                updatedAtMillis = 100L,
            )
        val newer = older.copy(chapterIndex = 2, updatedAtMillis = 200L)
        val invalidLocation = older.copy(chapterIndex = 3, paragraph = -1, character = 0, updatedAtMillis = 300L)
        val invalidTime = older.copy(chapterIndex = 4, updatedAtMillis = -1L)
        val otherAccount = older.copy(account = "account-b", chapterIndex = 5, updatedAtMillis = 50L)

        val selected = listOf(older, newer, invalidLocation, invalidTime, otherAccount).latestNovelPositions()
        assertEquals(listOf(2, 5), selected.map { it.chapterIndex })
    }

    @Test
    fun novelPositionsFallBackToOlderValidWhenNewerCandidateInvalid() {
        val valid =
            NovelPositionBackup(
                account = "account-a",
                pathword = "novel",
                volumeId = "volume",
                chapterIndex = 1,
                index = 2,
                offset = 3,
                mode = 0,
                updatedAtMillis = 100L,
            )
        val invalidPair = valid.copy(chapterIndex = 2, paragraph = 0, character = null, updatedAtMillis = 200L)
        val negativeCharacter = valid.copy(chapterIndex = 3, paragraph = 0, character = -1, updatedAtMillis = 300L)
        val negativeTime = valid.copy(chapterIndex = 4, updatedAtMillis = -5L)

        val selected = listOf(invalidPair, negativeCharacter, negativeTime, valid).latestNovelPositions()
        assertEquals(listOf(1), selected.map { it.chapterIndex })
    }

    @Test
    fun novelPositionsTieKeepsFirstAndSkipsBlankPathOrVolume() {
        val first =
            NovelPositionBackup(
                account = "account-a",
                pathword = "novel",
                volumeId = "volume",
                chapterIndex = 1,
                index = 2,
                offset = 3,
                mode = 0,
                updatedAtMillis = 200L,
            )
        val sameKeySameTime = first.copy(chapterIndex = 2)
        val otherVolume = first.copy(volumeId = "volume-2", chapterIndex = 3, updatedAtMillis = 100L)
        val blankPath = first.copy(pathword = " ", chapterIndex = 4, updatedAtMillis = 500L)
        val blankVolume = first.copy(volumeId = "", chapterIndex = 5, updatedAtMillis = 500L)

        val selected =
            listOf(first, sameKeySameTime, otherVolume, blankPath, blankVolume).latestNovelPositions()
        assertEquals(listOf(1, 3), selected.map { it.chapterIndex })
    }
}
