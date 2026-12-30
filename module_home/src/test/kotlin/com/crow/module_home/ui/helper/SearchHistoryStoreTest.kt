package com.crow.module_home.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

        // 历史列表与开关各访问一个当前账号键，不触碰其他账号分区或旧公共键
        assertEquals(2, storage.accessedKeys.size)
        assertTrue(storage.accessedKeys.all { "USER:alice" in it })
        assertTrue(SearchHistoryStore.LEGACY_KEY !in storage.accessedKeys)
    }

    @Test
    fun historySwitchDefaultsOnAndIsolatesAccountsAndGuest() {
        val storage = FakeStorage()
        assertTrue(SearchHistoryStore.isHistoryEnabled("", storage))
        assertTrue(SearchHistoryStore.isHistoryEnabled("alice", storage))
        assertTrue(SearchHistoryStore.isHistoryEnabled("GUEST", storage))

        assertFalse(SearchHistoryStore.setHistoryEnabled("alice", false, storage))
        assertFalse(SearchHistoryStore.isHistoryEnabled("alice", storage))
        assertTrue(SearchHistoryStore.isHistoryEnabled("", storage))
        assertTrue(SearchHistoryStore.isHistoryEnabled("GUEST", storage))

        assertFalse(SearchHistoryStore.setHistoryEnabled("", false, storage))
        assertFalse(SearchHistoryStore.isHistoryEnabled("", storage))
        assertFalse(SearchHistoryStore.isHistoryEnabled("alice", storage))
        assertTrue(SearchHistoryStore.isHistoryEnabled("GUEST", storage))

        assertTrue(SearchHistoryStore.setHistoryEnabled("alice", true, storage))
        assertTrue(SearchHistoryStore.isHistoryEnabled("alice", storage))
        assertFalse(SearchHistoryStore.isHistoryEnabled("", storage))
        // 命名用户 "GUEST" 未被关闭，应保持开启；游客 "" 已关闭，alice 重开不影响两者
        assertTrue(SearchHistoryStore.isHistoryEnabled("GUEST", storage))
    }

    @Test
    fun disabledHistoryHidesOldRecordsAndBlocksWritesUntilReenabled() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "旧词一", storage)
        SearchHistoryStore.add("alice", "旧词二", storage)
        SearchHistoryStore.add("", "游客词", storage)

        SearchHistoryStore.setHistoryEnabled("alice", false, storage)
        assertTrue(SearchHistoryStore.load("alice", storage).isEmpty())
        // 关闭期间搜索（含自动提交、旧回调）不写入新词，也不覆盖已有记录
        assertTrue(SearchHistoryStore.add("alice", "关闭期间", storage).isEmpty())
        assertTrue(SearchHistoryStore.remove("alice", "旧词一", storage).isEmpty())
        assertTrue(SearchHistoryStore.load("alice", storage).isEmpty())
        assertEquals(listOf("游客词"), SearchHistoryStore.load("", storage))

        SearchHistoryStore.setHistoryEnabled("alice", true, storage)
        assertEquals(listOf("旧词二", "旧词一"), SearchHistoryStore.load("alice", storage))
        assertTrue("关闭期间" !in SearchHistoryStore.load("alice", storage))
    }

    @Test
    fun clearWorksWhileDisabledAndKeepsSwitchState() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "a", storage)
        SearchHistoryStore.add("", "guest", storage)
        SearchHistoryStore.setHistoryEnabled("alice", false, storage)

        assertTrue(SearchHistoryStore.clear("alice", storage).isEmpty())
        assertTrue(SearchHistoryStore.load("alice", storage).isEmpty())
        assertFalse(SearchHistoryStore.isHistoryEnabled("alice", storage))
        assertEquals(listOf("guest"), SearchHistoryStore.load("", storage))

        SearchHistoryStore.setHistoryEnabled("alice", true, storage)
        assertTrue(SearchHistoryStore.load("alice", storage).isEmpty())
        assertEquals(listOf("guest"), SearchHistoryStore.load("", storage))
    }

    @Test
    fun switchKeysNeverCollideWithHistoryKeysOrAccountNames() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "a", storage)
        SearchHistoryStore.add("GUEST", "g", storage)
        SearchHistoryStore.add("", "guest", storage)
        val historyKeys = storage.values.keys.toSet()

        SearchHistoryStore.setHistoryEnabled("alice", false, storage)
        SearchHistoryStore.setHistoryEnabled("GUEST", false, storage)
        SearchHistoryStore.setHistoryEnabled("", false, storage)
        val optionKeys = storage.values.keys - historyKeys

        assertEquals(3, optionKeys.size)
        assertTrue(optionKeys.none { it in historyKeys })
        assertTrue(historyKeys.none { it in optionKeys })
        assertTrue(storage.values.keys.none { it == SearchHistoryStore.LEGACY_KEY })
    }

    @Test
    fun undoRemoveRestoresOrderAndCapsAtMax() {
        val storage = FakeStorage()
        for (index in 1..SearchHistoryStore.MAX) {
            SearchHistoryStore.add("alice", "k$index", storage)
        }
        val before = SearchHistoryStore.load("alice", storage)
        val after = SearchHistoryStore.remove("alice", "k4", storage)
        val snapshot =
            SearchHistoryUndo(
                account = "alice",
                before = before + "溢出",
                after = after,
                action = SearchHistoryUndoAction.Remove,
            )

        assertEquals(before, SearchHistoryStore.restore("alice", snapshot, storage))
        assertEquals(before, SearchHistoryStore.load("alice", storage))
        assertNull(SearchHistoryStore.restore("alice", snapshot, storage))
    }

    @Test
    fun undoClearRestoresOriginalOrder() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "一", storage)
        SearchHistoryStore.add("alice", "二", storage)
        SearchHistoryStore.add("alice", "三", storage)
        val before = SearchHistoryStore.load("alice", storage)
        val after = SearchHistoryStore.clear("alice", storage)
        val snapshot =
            SearchHistoryUndo(
                account = "alice",
                before = before,
                after = after,
                action = SearchHistoryUndoAction.Clear,
            )

        assertEquals(before, SearchHistoryStore.restore("alice", snapshot, storage))
        assertEquals(before, SearchHistoryStore.load("alice", storage))
    }

    @Test
    fun undoRejectsDifferentAccount() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "公共词", storage)
        SearchHistoryStore.add("alice", "甲词", storage)
        val before = SearchHistoryStore.load("alice", storage)
        val after = SearchHistoryStore.remove("alice", "甲词", storage)
        SearchHistoryStore.add("bob", "公共词", storage)
        SearchHistoryStore.add("bob", "乙词", storage)
        val bobAfter = SearchHistoryStore.remove("bob", "乙词", storage)
        val snapshot =
            SearchHistoryUndo(
                account = "alice",
                before = before,
                after = after,
                action = SearchHistoryUndoAction.Remove,
            )

        // 两账号共享相同的非空删除后列表，仅被删词不同，避免列表差异造成误拒
        assertTrue(after.isNotEmpty())
        assertEquals(after, bobAfter)
        assertNull(SearchHistoryStore.restore("bob", snapshot, storage))
        assertEquals(after, SearchHistoryStore.load("alice", storage))
        assertEquals(bobAfter, SearchHistoryStore.load("bob", storage))
        assertEquals(before, SearchHistoryStore.restore("alice", snapshot, storage))
        assertEquals(before, SearchHistoryStore.load("alice", storage))
        assertEquals(bobAfter, SearchHistoryStore.load("bob", storage))
    }

    @Test
    fun undoRequiresHistoryEnabled() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "a", storage)
        SearchHistoryStore.add("alice", "b", storage)
        val before = SearchHistoryStore.load("alice", storage)
        val after = SearchHistoryStore.remove("alice", "a", storage)
        val snapshot =
            SearchHistoryUndo(
                account = "alice",
                before = before,
                after = after,
                action = SearchHistoryUndoAction.Remove,
            )

        SearchHistoryStore.setHistoryEnabled("alice", false, storage)
        assertNull(SearchHistoryStore.restore("alice", snapshot, storage))
        SearchHistoryStore.setHistoryEnabled("alice", true, storage)
        assertEquals(listOf("b"), SearchHistoryStore.load("alice", storage))
    }

    @Test
    fun undoKeepsNewDataWhenUnderlyingChanged() {
        val storage = FakeStorage()
        SearchHistoryStore.add("alice", "a", storage)
        SearchHistoryStore.add("alice", "b", storage)
        val removeBefore = SearchHistoryStore.load("alice", storage)
        val removeAfter = SearchHistoryStore.remove("alice", "a", storage)
        val removeSnapshot =
            SearchHistoryUndo(
                account = "alice",
                before = removeBefore,
                after = removeAfter,
                action = SearchHistoryUndoAction.Remove,
            )
        SearchHistoryStore.add("alice", "new", storage)
        assertNull(SearchHistoryStore.restore("alice", removeSnapshot, storage))
        assertEquals(listOf("new", "b"), SearchHistoryStore.load("alice", storage))

        val clearBefore = SearchHistoryStore.load("alice", storage)
        val clearAfter = SearchHistoryStore.clear("alice", storage)
        val clearSnapshot =
            SearchHistoryUndo(
                account = "alice",
                before = clearBefore,
                after = clearAfter,
                action = SearchHistoryUndoAction.Clear,
            )
        SearchHistoryStore.add("alice", "fresh", storage)
        assertNull(SearchHistoryStore.restore("alice", clearSnapshot, storage))
        assertEquals(listOf("fresh"), SearchHistoryStore.load("alice", storage))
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
