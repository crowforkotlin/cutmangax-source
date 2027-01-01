package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalHistoryTest {
    private val record = LocalHistoryItem("u", "book", "chapter", 1, 10L)

    @Test fun unchangedHistoryKeepsCloudPages() {
        assertEquals(false, needsHistoryRefresh(listOf(record), listOf(record.copy()), 30))
        assertEquals(false, needsHistoryRefresh(emptyList(), emptyList(), 1))
    }

    @Test fun returningAfterReadingRefreshesChangedHistory() {
        assertEquals(true, needsHistoryRefresh(listOf(record), listOf(record.copy(mPage = 2)), 30))
        assertEquals(true, needsHistoryRefresh(emptyList(), listOf(record), 1))
    }

    @Test fun failedLocalReadKeepsCloudPagesButEmptyCloudRetries() {
        assertEquals(false, needsHistoryRefresh(listOf(record), null, 30))
        assertEquals(true, needsHistoryRefresh(listOf(record), null, 0))
    }

    @Test fun savedPathDoesNotScanPagingResults() {
        assertEquals("book-1", resolveHistoryPath("book-1", "u") { error("unexpected scan") })
    }

    @Test fun legacyHistoryUsesExactUuidOnly() {
        assertEquals(
            "right",
            resolveHistoryPath(null, "u") {
                sequenceOf("v" to "wrong", "u" to "", "u" to "right", "u" to "right")
            },
        )
        assertEquals(null, resolveHistoryPath(null, "u") { sequenceOf("v" to "wrong") })
    }

    @Test fun conflictingOrMissingIdentifiersDoNotGuess() {
        assertEquals(null, resolveHistoryPath("", "u") { sequenceOf("u" to "a", "u" to "b") })
        assertEquals(null, resolveHistoryPath(null, "") { sequenceOf("" to "a") })
    }

    @Test fun malformedBackupPathCannotChangeDestination() {
        for (path in listOf("../a", "a/b", "a?offline=true", "a#b", "%2F", "..", " ")) {
            assertEquals(null, historyPath(path))
        }
    }

    @Test
    fun displaysSavedPageWithoutShifting() {
        assertEquals("第 1 页", historyProgress("", 1, "章级进度") { "第 $it 页" })
        assertEquals("第4.2话 · 第 4 页", historyProgress("第4.2话", 4, "章级进度") { "第 $it 页" })
        assertEquals("第 16 页", historyProgress("", 16, "章级进度") { "第 $it 页" })
    }

    @Test
    fun formatsOnlyPositivePages() {
        assertEquals("Ch. 3 · Page 8", historyProgress("Ch. 3", 8, "Chapter") { "Page $it" })
        assertEquals("Chapter", historyProgress("", 0, "Chapter") { error("No saved page") })
    }

    @Test
    fun chapterOnlyHasNoPageNumber() {
        assertEquals("第4话", historyProgress("第4话", -1, "章级进度") { "第 $it 页" })
        assertEquals("章级进度", historyProgress("", 0, "章级进度") { "第 $it 页" })
    }

    @Test
    fun coverWidthUsesAvailableWidthWithCap() {
        assertEquals(62, historyCoverWidth(240, 96))
        assertEquals(78, historyCoverWidth(300, 96))
        assertEquals(96, historyCoverWidth(600, 96))
        assertEquals(40, historyCoverWidth(200, 40))
        assertEquals(0, historyCoverWidth(0, 96))
    }
}
