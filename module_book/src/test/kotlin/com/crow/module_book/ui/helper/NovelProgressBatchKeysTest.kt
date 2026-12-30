package com.crow.module_book.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class NovelProgressBatchKeysTest {
    private fun newKey(
        account: String,
        pathword: String,
        volumeId: String,
    ): String = "N2:${account.length}:$account:${pathword.length}:$pathword:$volumeId"

    private fun oldGuestKey(
        pathword: String,
        volumeId: String,
    ): String = NovelProgressStore.key("", pathword, volumeId)

    @Test
    fun matchedBookKeys_newKeysMatchOnlyOwnerAndExactSelectedPath() {
        val account = "reader"
        val selected = newKey(account, "book", "1")
        val keys =
            listOf(
                selected,
                newKey(account, "book-2", "1"),
                newKey(account, "bookmark", "1"),
                newKey("other", "book", "1"),
                newKey("", "book", "1"),
                oldGuestKey("book", "1"),
                "N2:broken",
                "unrelated",
            )

        val result =
            NovelProgressStore.matchedBookKeys(
                keys = keys,
                account = account,
                pathwords = listOf("book"),
                guestPaths = listOf("book", "book-2", "bookmark"),
            )

        assertEquals(listOf(selected), result)
    }

    @Test
    fun matchedBookKeys_guestMatchesLegacyAndNewKeysWithLongestKnownPath() {
        val selectedNew = newKey("", "book", "1")
        val selectedOld = oldGuestKey("book", "1-2")
        val keys =
            listOf(
                selectedNew,
                newKey("", "book-2", "1"),
                newKey("other", "book", "1"),
                selectedOld,
                oldGuestKey("book-2", "1-2"),
                oldGuestKey("bookmark", "1"),
            )

        val result =
            NovelProgressStore.matchedBookKeys(
                keys = keys,
                account = "",
                pathwords = listOf("book"),
                guestPaths = listOf("book", "book-2", "bookmark"),
            )

        assertEquals(listOf(selectedNew, selectedOld), result)
    }

    @Test
    fun matchedBookKeys_selectsSiblingPathWithoutPrefixCollision() {
        val selectedBook = oldGuestKey("book", "1")
        val selectedBook2 = oldGuestKey("book-2", "2")
        val keys =
            listOf(
                selectedBook,
                selectedBook2,
                oldGuestKey("book-2-extra", "3"),
                newKey("", "book-2", "4"),
            )

        val result =
            NovelProgressStore.matchedBookKeys(
                keys = keys,
                account = "",
                pathwords = listOf("book", "book-2"),
                guestPaths = listOf("book", "book-2", "book-2-extra"),
            )

        assertEquals(listOf(selectedBook, selectedBook2, newKey("", "book-2", "4")), result)
    }

    @Test
    fun matchedBookKeys_emptyOrBlankTargetsReturnEmpty() {
        val keys =
            listOf(
                newKey("", "book", "1"),
                oldGuestKey("book", "1"),
            )

        assertEquals(
            emptyList<String>(),
            NovelProgressStore.matchedBookKeys(keys, "", emptyList(), listOf("book")),
        )
        assertEquals(
            emptyList<String>(),
            NovelProgressStore.matchedBookKeys(keys, "", listOf("", " "), listOf("book")),
        )
    }
}
