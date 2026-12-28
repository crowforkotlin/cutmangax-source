package com.crow.module_home.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHistoryStoreTest {
    @Test
    fun guestAndAccountAreIsolated() {
        val storage = FakeStorage()
        SearchHistoryStore.add("", "游客词", storage)
        SearchHistoryStore.add("alice", "账号词", storage)
        SearchHistoryStore.add("bob", "另一账号", storage)
        SearchHistoryStore.add("GUEST", "同名账号", storage)

        assertEquals(listOf("游客词"), SearchHistoryStore.load("", storage))
        assertEquals(listOf("账号词"), SearchHistoryStore.load("alice", storage))
        assertEquals(listOf("另一账号"), SearchHistoryStore.load("bob", storage))
        assertEquals(listOf("同名账号"), SearchHistoryStore.load("GUEST", storage))
    }

    @Test
    fun legacyKeyIsPreservedButNeverReadOrWritten() {
        val legacyRaw = "[\"旧关键词\"]"
        val storage = FakeStorage(mapOf(SearchHistoryStore.LEGACY_KEY to legacyRaw))

        assertTrue(SearchHistoryStore.load("", storage).isEmpty())
        assertEquals(listOf("新关键词"), SearchHistoryStore.add("", "新关键词", storage))
        assertEquals(legacyRaw, storage.values[SearchHistoryStore.LEGACY_KEY])

        SearchHistoryStore.remove("", "新关键词", storage)
        SearchHistoryStore.clear("", storage)
        assertEquals(legacyRaw, storage.values[SearchHistoryStore.LEGACY_KEY])
        assertTrue(SearchHistoryStore.load("alice", storage).isEmpty())
    }

    @Test
    fun keepsTenItemsAndDeduplicatesIgnoringCase() {
        val storage = FakeStorage()
        for (index in 1..12) {
            SearchHistoryStore.add("alice", "k$index", storage)
        }
        assertEquals((12 downTo 3).map { "k$it" }, SearchHistoryStore.load("alice", storage))

        SearchHistoryStore.add("alice", "  Kotlin  ", storage)
        SearchHistoryStore.add("alice", "kotlin", storage)
        val expected = listOf("kotlin") + (12 downTo 4).map { "k$it" }
        assertEquals(expected, SearchHistoryStore.load("alice", storage))
    }

    @Test
    fun removeAndClearOnlyAffectCurrentPartition() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "a", storage)
        SearchHistoryStore.add("alice", "b", storage)
        SearchHistoryStore.add("", "a", storage)

        assertEquals(listOf("b"), SearchHistoryStore.remove("alice", "a", storage))
        assertEquals(listOf("a"), SearchHistoryStore.load("", storage))

        assertTrue(SearchHistoryStore.clear("alice", storage).isEmpty())
        assertTrue(SearchHistoryStore.load("alice", storage).isEmpty())
        assertEquals(listOf("a"), SearchHistoryStore.load("", storage))
    }

    @Test
    fun eachOperationTouchesSinglePartitionKey() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "first", storage)
        SearchHistoryStore.add("alice", "second", storage)
        SearchHistoryStore.remove("alice", "first", storage)
        SearchHistoryStore.load("alice", storage)

        assertEquals(1, storage.accessedKeys.size)
        assertTrue(SearchHistoryStore.LEGACY_KEY !in storage.accessedKeys)
    }

    private class FakeStorage(
        initial: Map<String, String> = emptyMap(),
    ) : SearchHistoryStorage {
        val values = initial.toMutableMap()
        val accessedKeys = mutableSetOf<String>()

        override fun getString(key: String): String? {
            accessedKeys += key
            return values[key]
        }

        override fun putString(
            key: String,
            value: String,
        ) {
            accessedKeys += key
            values[key] = value
        }

        override fun remove(key: String) {
            accessedKeys += key
            values.remove(key)
        }
    }
}
