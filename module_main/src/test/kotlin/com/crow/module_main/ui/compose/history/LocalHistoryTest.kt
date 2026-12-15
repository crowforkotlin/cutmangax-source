package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalHistoryTest {
    @Test fun savedPathDoesNotScanPagingResults() {
        assertEquals("book-1", resolveHistoryPath("book-1", "u") { error("unexpected scan") })
    }

    @Test fun legacyHistoryUsesExactUuidOnly() {
        assertEquals("right", resolveHistoryPath(null, "u") {
            sequenceOf("v" to "wrong", "u" to "", "u" to "right", "u" to "right")
        })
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
        assertEquals("第 1 页", historyProgress("", 1))
        assertEquals("第4.2话 · 第 4 页", historyProgress("第4.2话", 4))
        assertEquals("第 16 页", historyProgress("", 16))
    }

    @Test
    fun chapterOnlyHasNoPageNumber() {
        assertEquals("第4话", historyProgress("第4话", -1))
        assertEquals("章级进度", historyProgress("", 0))
    }
}
