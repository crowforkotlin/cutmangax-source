package com.crow.module_home.ui.helper

import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.baseMMKV
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/** 撤销提示类型：只用于区分文案，不携带关键词内容。 */
internal enum class SearchHistoryUndoAction {
    Remove,
    Clear,
}

/** 页面内一次删除的不可持久化快照，after 用于核对底层历史是否仍与删除后一致。 */
internal data class SearchHistoryUndo(
    val account: String,
    val before: List<String>,
    val after: List<String>,
    val action: SearchHistoryUndoAction,
)

/**
 * 搜索页最近提交过的关键词。
 *
 * 只存本机，最多 [MAX] 条、最新的在前；同一关键词忽略大小写去重。
 * 用 MMKV 一段 JSON 保存：条数少、每次搜索整表重写，不值得为它建 Room 表。
 *
 * 历史按调用方显式传入的账号分区存储，空账号归入游客分区；
 * 旧公共键归属不明，保留旧数据但不再读取或写入。
 */
object SearchHistoryStore {
    const val MAX = 10

    /** 旧版全局公共键，仅保留旧数据，不再读取或覆盖。 */
    internal const val LEGACY_KEY = "H-SEARCH-HISTORY"

    private const val GUEST_KEY = "$LEGACY_KEY#GUEST"
    private const val ACCOUNT_KEY_PREFIX = "$LEGACY_KEY#USER:"

    // 开关使用独立命名空间，避免与历史列表键或任意账号名拼接后碰撞
    private const val OPTION_KEY_PREFIX = "$LEGACY_KEY#OPTION:RECORD_HISTORY#"
    private const val OPTION_GUEST_KEY = "${OPTION_KEY_PREFIX}GUEST"
    private const val OPTION_ACCOUNT_KEY_PREFIX = "${OPTION_KEY_PREFIX}USER:"
    private const val OPTION_ENABLED = "1"
    private const val OPTION_DISABLED = "0"
    private val serializer = ListSerializer(String.serializer())

    /**
     * 当前账号是否允许记录搜索历史，默认开启。
     *
     * 只认显式写入的关闭值，缺失或空值都按默认开启处理，兼容已有安装数据。
     */
    internal fun isHistoryEnabled(
        account: String,
        storage: SearchHistoryStorage = MmkvStorage,
    ): Boolean = storage.getString(optionKeyOf(account)) != OPTION_DISABLED

    /** 按账号分区持久化开关，返回写入后的状态。 */
    internal fun setHistoryEnabled(
        account: String,
        enabled: Boolean,
        storage: SearchHistoryStorage = MmkvStorage,
    ): Boolean {
        storage.putString(optionKeyOf(account), if (enabled) OPTION_ENABLED else OPTION_DISABLED)
        return enabled
    }

    internal fun load(
        account: String,
        storage: SearchHistoryStorage = MmkvStorage,
    ): List<String> {
        // 关闭后立即隐藏已有记录，但底层数据保留，重新开启可恢复显示
        if (!isHistoryEnabled(account, storage)) return emptyList()
        return loadByKey(keyOf(account), storage)
    }

    internal fun add(
        account: String,
        keyword: String,
        storage: SearchHistoryStorage = MmkvStorage,
    ): List<String> {
        val key = keyOf(account)
        // 写入统一在存储层拦截，自动提交与旧回调都不会绕过开关
        if (!isHistoryEnabled(account, storage)) return emptyList()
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
        storage: SearchHistoryStorage = MmkvStorage,
    ): List<String> {
        val key = keyOf(account)
        if (!isHistoryEnabled(account, storage)) return emptyList()
        val updated = loadByKey(key, storage).filterNot { it == keyword }
        saveByKey(key, updated, storage)
        return updated
    }

    internal fun clear(
        account: String,
        storage: SearchHistoryStorage = MmkvStorage,
    ): List<String> {
        // 清空只移除历史列表键，保留当前账号开关状态，关闭状态下也可清空分区
        storage.remove(keyOf(account))
        return emptyList()
    }

    /**
     * 仅当账号一致、当前账号仍开启历史且底层列表等于删除后的结果时才写回。
     * 快照由页面持有，这里不保存任何全局待撤销状态；不一致时保留期间产生的新数据。
     */
    internal fun restore(
        account: String,
        snapshot: SearchHistoryUndo,
        storage: SearchHistoryStorage = MmkvStorage,
    ): List<String>? {
        if (snapshot.account != account || !isHistoryEnabled(account, storage)) return null
        val key = keyOf(account)
        if (loadByKey(key, storage) != snapshot.after) return null
        val restored = snapshot.before.take(MAX)
        saveByKey(key, restored, storage)
        return restored
    }

    private fun keyOf(account: String): String = if (account.isBlank()) GUEST_KEY else ACCOUNT_KEY_PREFIX + account

    private fun optionKeyOf(account: String): String = if (account.isBlank()) OPTION_GUEST_KEY else OPTION_ACCOUNT_KEY_PREFIX + account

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
