package com.crow.module_home.ui.helper

import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * 搜索页最近提交过的关键词。
 *
 * 只存本机，最多 [MAX] 条、最新的在前；同一关键词忽略大小写去重。
 * 用 MMKV 一段 JSON 保存：条数少、每次搜索整表重写，不值得为它建 Room 表。
 *
 * 历史按账号分区存储：账号名取自 [MangaXPreferencesConfig.mCopyName]，
 * 空值归入游客分区；旧公共键归属不明，保留旧数据但不再读取或写入。
 */
object SearchHistoryStore {
    const val MAX = 10

    /** 旧版全局公共键，仅保留旧数据，不再读取或覆盖。 */
    internal const val LEGACY_KEY = "H-SEARCH-HISTORY"

    private const val GUEST_KEY = "$LEGACY_KEY#GUEST"
    private const val ACCOUNT_KEY_PREFIX = "$LEGACY_KEY#USER:"
    private val serializer = ListSerializer(String.serializer())

    fun load(): List<String> = load(MangaXPreferencesConfig.mCopyName, MmkvStorage)

    /** 记录一次实际提交的关键词，返回更新后的列表。 */
    fun add(keyword: String): List<String> = add(MangaXPreferencesConfig.mCopyName, keyword, MmkvStorage)

    fun remove(keyword: String): List<String> = remove(MangaXPreferencesConfig.mCopyName, keyword, MmkvStorage)

    fun clear(): List<String> = clear(MangaXPreferencesConfig.mCopyName, MmkvStorage)

    internal fun load(
        account: String,
        storage: SearchHistoryStorage,
    ): List<String> = loadByKey(keyOf(account), storage)

    internal fun add(
        account: String,
        keyword: String,
        storage: SearchHistoryStorage,
    ): List<String> {
        val key = keyOf(account)
        val value = keyword.trim()
        if (value.isEmpty()) return loadByKey(key, storage)
        val previous = loadByKey(key, storage)
        val updated = (listOf(value) + previous.filterNot { it.equals(value, ignoreCase = true) }).take(MAX)
        saveByKey(key, updated, storage)
        return updated
    }

    internal fun remove(
        account: String,
        keyword: String,
        storage: SearchHistoryStorage,
    ): List<String> {
        val key = keyOf(account)
        val updated = loadByKey(key, storage).filterNot { it == keyword }
        saveByKey(key, updated, storage)
        return updated
    }

    internal fun clear(
        account: String,
        storage: SearchHistoryStorage,
    ): List<String> {
        storage.remove(keyOf(account))
        return emptyList()
    }

    private fun keyOf(account: String): String = if (account.isBlank()) GUEST_KEY else ACCOUNT_KEY_PREFIX + account

    private fun loadByKey(
        key: String,
        storage: SearchHistoryStorage,
    ): List<String> {
        val raw = storage.getString(key) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching { baseJson.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
            .take(MAX)
    }

    private fun saveByKey(
        key: String,
        items: List<String>,
        storage: SearchHistoryStorage,
    ) {
        storage.putString(key, baseJson.encodeToString(serializer, items))
    }
}

internal interface SearchHistoryStorage {
    fun getString(key: String): String?

    fun putString(
        key: String,
        value: String,
    )

    fun remove(key: String)
}

internal object MmkvStorage : SearchHistoryStorage {
    override fun getString(key: String): String? = baseMMKV.getString(key, "")

    override fun putString(
        key: String,
        value: String,
    ) {
        baseMMKV.putString(key, value)
    }

    override fun remove(key: String) {
        baseMMKV.removeValueForKey(key)
    }
}
