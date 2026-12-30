package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentReadingPagerLogicTest {
    private data class Entry(
        val account: String,
        val bookUuid: String,
        val updatedAt: Long,
    )

    @Test
    fun selectRecentReadingItemsFiltersAccountDeduplicatesAndKeepsQueryOrder() {
        val items =
            listOf(
                Entry(account = "a", bookUuid = "b1", updatedAt = 30L),
                Entry(account = "b", bookUuid = "old", updatedAt = 99L),
                Entry(account = "a", bookUuid = "b2", updatedAt = 20L),
                Entry(account = "a", bookUuid = "b1", updatedAt = 10L),
                Entry(account = "a", bookUuid = "b3", updatedAt = 5L),
                Entry(account = "a", bookUuid = "b4", updatedAt = 1L),
            )

        val result =
            selectRecentReadingItems(
                expectedAccount = "a",
                items = items,
                accountOf = { it.account },
                bookUuidOf = { it.bookUuid },
            )

        assertEquals(listOf("b1", "b2", "b3"), result.map { it.bookUuid })
        assertEquals(listOf(30L, 20L, 5L), result.map { it.updatedAt })
    }

    @Test
    fun selectRecentReadingItemsRespectsExplicitLimitAndEmptyInput() {
        val items =
            listOf(
                Entry(account = "a", bookUuid = "b1", updatedAt = 3L),
                Entry(account = "a", bookUuid = "b2", updatedAt = 2L),
            )

        val result =
            selectRecentReadingItems(
                expectedAccount = "a",
                items = items,
                accountOf = { it.account },
                bookUuidOf = { it.bookUuid },
                limit = 1,
            )

        assertEquals(listOf("b1"), result.map { it.bookUuid })
        val emptyResult =
            selectRecentReadingItems(
                expectedAccount = "a",
                items = items,
                accountOf = { it.account },
                bookUuidOf = { it.bookUuid },
                limit = 0,
            )
        assertTrue(emptyResult.isEmpty())
    }

    @Test
    fun shouldHideRecentReadingOnlyMatchesPersistedLatestTimestamp() {
        assertTrue(shouldHideRecentReading(dismissedAt = 5_000L, latestUpdatedAt = 5_000L))
        assertFalse(shouldHideRecentReading(dismissedAt = -1L, latestUpdatedAt = 5_000L))
        assertFalse(shouldHideRecentReading(dismissedAt = 5_000L, latestUpdatedAt = 6_000L))
    }

    @Test
    fun recentReadingHideKeySeparatesAccountsAndBookTypes() {
        assertEquals("recent-hidden:1:a:0", recentReadingHideKey(account = "a", type = 0))
        assertNotEquals(
            recentReadingHideKey(account = "a", type = 0),
            recentReadingHideKey(account = "a", type = 1),
        )
        assertNotEquals(
            recentReadingHideKey(account = "a", type = 0),
            recentReadingHideKey(account = "b", type = 0),
        )
        assertNotEquals(
            recentReadingHideKey(account = "a:b", type = 0),
            recentReadingHideKey(account = "a", type = 1),
        )
    }

    @Test
    fun recentReadingPageIndexClampsRemovedPagesAndEmptyList() {
        assertEquals(2, recentReadingPageIndex(currentPage = 2, pageCount = 3))
        assertEquals(1, recentReadingPageIndex(currentPage = 2, pageCount = 2))
        assertEquals(0, recentReadingPageIndex(currentPage = -1, pageCount = 3))
        assertEquals(0, recentReadingPageIndex(currentPage = 1, pageCount = 0))
    }

    @Test
    fun recentReadingStampDistinguishesNewBookAndNewTimestamp() {
        val first = RecentReadingStamp(bookUuid = "book-a", updatedAt = 100L)

        assertEquals(first, RecentReadingStamp(bookUuid = "book-a", updatedAt = 100L))
        assertNotEquals(first, RecentReadingStamp(bookUuid = "book-b", updatedAt = 100L))
        assertNotEquals(first, RecentReadingStamp(bookUuid = "book-a", updatedAt = 101L))
    }
}
