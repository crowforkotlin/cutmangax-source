package com.crow.module_home.ui.helper

import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.baseMMKV
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * 搜索页最近提交过的关键词。
 *
 * 只存本机，最多 [MAX] 条、最新的在前；同一关键词忽略大小写去重。
 * 用 MMKV 一段 JSON 保存：条数少、每次搜索整表重写，不值得为它建 Room 表。
 */
object SearchHistoryStore {
    const val MAX = 10

    private const val KEY = "H-SEARCH-HISTORY"
    private val serializer = ListSerializer(String.serializer())

    fun load(): List<String> {
        val raw = baseMMKV.getString(KEY, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching { baseJson.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
            .take(MAX)
    }

    /** 记录一次实际提交的关键词，返回更新后的列表。 */
    fun add(keyword: String): List<String> {
        val value = keyword.trim()
        if (value.isEmpty()) return load()
        val updated = (listOf(value) + load().filterNot { it.equals(value, ignoreCase = true) }).take(MAX)
        save(updated)
        return updated
    }

    fun remove(keyword: String): List<String> {
        val updated = load().filterNot { it == keyword }
        save(updated)
        return updated
    }

    fun clear(): List<String> {
        baseMMKV.removeValueForKey(KEY)
        return emptyList()
    }

    private fun save(items: List<String>) {
        baseMMKV.putString(KEY, baseJson.encodeToString(serializer, items))
    }
}
