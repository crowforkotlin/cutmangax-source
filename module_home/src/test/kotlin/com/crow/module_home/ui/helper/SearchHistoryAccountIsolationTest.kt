package com.crow.module_home.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Test

/** 搜索历史显式账号读写与账号切换后旧回调隔离。 */
class SearchHistoryAccountIsolationTest {
    private class FakeStorage : SearchHistoryStorage {
        private val values = mutableMapOf<String, String>()

        override fun getString(key: String): String? = values[key]

        override fun putString(
            key: String,
            value: String,
        ) {
            values[key] = value
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    @Test
    fun explicitAccountIsolatesHistory() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "one", storage)
        SearchHistoryStore.add("bob", "two", storage)
        SearchHistoryStore.add("", "guest", storage)

        assertEquals(listOf("one"), SearchHistoryStore.load("alice", storage))
        assertEquals(listOf("two"), SearchHistoryStore.load("bob", storage))
        assertEquals(listOf("guest"), SearchHistoryStore.load("  ", storage))
    }

    @Test
    fun staleCallbackOnlyTouchesOldAccount() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "old", storage)
        SearchHistoryStore.add("bob", "new", storage)

        // 模拟切到 bob 后旧 alice 回调才到达：只允许改动旧账号分区。
        assertEquals(emptyList<String>(), SearchHistoryStore.remove("alice", "old", storage))
        SearchHistoryStore.clear("alice", storage)
        assertEquals(emptyList<String>(), SearchHistoryStore.load("alice", storage))
        assertEquals(listOf("new"), SearchHistoryStore.load("bob", storage))
    }
}
