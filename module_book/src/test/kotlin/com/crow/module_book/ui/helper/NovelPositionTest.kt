package com.crow.module_book.ui.helper

import com.crow.module_book.reader.novel.NovelLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NovelPositionTest {
    @Test fun legacyDataAndOriginalPositionRoundTrip() {
        assertEquals(NovelProgressStore.Progress(2, 3, 20, 0), NovelProgressStore.decode("2|3|20"))
        assertEquals(NovelProgressStore.Progress(2, 5, 0, 1), NovelProgressStore.decode("2|5|0|1"))
        val saved = NovelProgressStore.Progress(2, 5, 0, 1, NovelLocation(2, 7, 8), 33L)
        assertEquals(saved, NovelProgressStore.decode(NovelProgressStore.encode(saved)))
        for (bad in listOf("", "2|3", "-1|3|4", "1|3|4|9", "1|2|3|1|-1|6|10", "1|2|3|0|0|0|-4")) {
            assertNull(NovelProgressStore.decode(bad))
        }
    }

    @Test fun sixFieldPositionsSurviveUpgradeAndBackupsWithoutGuessingTheirAge() {
        val fromMain = NovelProgressStore.Progress(2, 5, 0, 1, NovelLocation(2, 7, 8))
        val raw = "2|5|0|1|7|8"
        assertEquals(fromMain, NovelProgressStore.decode(raw))
        val entries = NovelProgressStore.collectEntries(listOf("N2:1:a:1:b:v"), listOf("old" to "vol")) { raw }
        assertEquals(listOf("a", ""), entries.map { it.account })
        assertEquals(listOf(fromMain, fromMain), entries.map { it.progress })
        assertEquals(false, NovelProgressStore.newerThanLocal(fromMain.copy(updatedAt = 123), fromMain))
        val stamped = fromMain.copy(updatedAt = 456)
        assertEquals("2|5|0|1|7|8|456", NovelProgressStore.encode(stamped))
        assertEquals(stamped, NovelProgressStore.decode(NovelProgressStore.encode(stamped)))
        assertEquals(true, NovelProgressStore.decode("2|-1|0|1")?.isAtEnd)
        assertNull(NovelProgressStore.decode("2|5|0|1|7"))
        assertNull(NovelProgressStore.decode("2|5|0|1|7|8|456|9"))
    }

    @Test fun clearBookSelectsBothGuestFormatsAndLeavesOtherBooksAndAccountsAlone() {
        fun matches(
            key: String,
            account: String,
            path: String,
        ) = NovelProgressStore.matchesBook(key, account, path, listOf("book-2"))

        assertEquals(false, matches("N-PROGRESS-book-2-42", "", "book"))
        assertEquals(true, matches("N-PROGRESS-book-42", "", "book"))
        assertEquals(true, matches("N2:0::4:book:42", "", "book"))
        assertEquals(false, matches("N2:0::6:book-2:42", "", "book"))
        assertEquals(false, matches("N2:1:a:4:book:42", "", "book"))
        assertEquals(true, matches("N2:1:a:4:book:42", "a", "book"))
        assertEquals(false, matches("N2:1:b:4:book:42", "a", "book"))
    }

    @Test fun restoreRejectsLocationsOutsideRevisedText() {
        val text = listOf("第一段", "第二段")
        assertEquals(NovelLocation(0, 1, 3), NovelLocation(0, 1, 3).validIn(text))
        assertNull(NovelLocation(0, 0, 4).validIn(text))
        assertNull(NovelLocation(0, 2, 0).validIn(text))
        assertNull(NovelLocation(0, 0, -1).validIn(text))
        assertNull(NovelLocation(0, 0, 0).validIn(emptyList()))
    }

    @Test fun backupKeysUseLengthsAndKeepAccountsSeparate() {
        assertEquals(Triple("", "book-1", "vol:2"), NovelProgressStore.parseKey("N2:0::6:book-1:vol:2"))
        val key = NovelProgressStore.key("a:b", "x:y", "v:3")
        assertEquals(Triple("a:b", "x:y", "v:3"), NovelProgressStore.parseKey(key))
        assertNull(NovelProgressStore.parseKey("N2:4000000000:broken"))
        assertNull(NovelProgressStore.parseKey("N2:0::3:xx:"))
    }

    @Test fun ambiguousLegacyKeysAreSkippedAndNewFormatWins() {
        val raw = mapOf("N-PROGRESS-a-b-c" to "2|3|4", "N2:0::3:a-b:c" to "4|5|6|0")
        val paths = listOf("a-b" to "c", "a" to "b-c")
        assertEquals(emptyList<NovelProgressStore.Entry>(), NovelProgressStore.collectEntries(emptyList(), paths, raw::get))
        assertEquals(
            2,
            NovelProgressStore
                .collectEntries(emptyList(), paths.take(1), raw::get)
                .single()
                .progress.chapterIndex,
        )
        assertEquals(
            4,
            NovelProgressStore
                .collectEntries(raw.keys.toList(), paths.take(1), raw::get)
                .single()
                .progress.chapterIndex,
        )
    }

    @Test fun olderAndRepeatedBackupsNeverReplaceCurrentPosition() {
        val old = NovelProgressStore.Progress(1, 2, 0, 1)
        val previous = old.copy(updatedAt = 20)
        val current = old.copy(updatedAt = 30)
        assertEquals(true, NovelProgressStore.newerThanLocal(old, null))
        assertEquals(false, NovelProgressStore.newerThanLocal(old, current))
        assertEquals(false, NovelProgressStore.newerThanLocal(previous, current))
        assertEquals(false, NovelProgressStore.newerThanLocal(current, current))
        assertEquals(true, NovelProgressStore.newerThanLocal(current, previous))
        assertEquals(false, NovelProgressStore.newerThanLocal(current.copy(offset = -1), previous))
    }
}
