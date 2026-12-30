package com.crow.module_book.reader.novel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crow.base.tools.extensions.baseMMKV
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

internal object NovelBackgroundEdits {
    private const val KEY = "B-NOVEL-BACKGROUND-EDITS"
    private val cache =
        NovelBackgroundEditCache(
            read = { baseMMKV.getString(KEY, null) },
            write = { baseMMKV.encode(KEY, it) },
        )

    fun get(uri: String): NovelBackgroundEdit = cache.get(uri)

    fun save(
        uri: String,
        edit: NovelBackgroundEdit,
    ): Boolean = cache.save(uri, edit)

    fun remove(uri: String) = cache.remove(uri)

    fun retain(paths: List<String>) = cache.retain(paths)
}

/**
 * 背景编辑只保存私有文件的短标识，避免把设备路径写入配置。
 * 缓存使用可观察状态，参数变更后阅读界面能立即刷新。
 */
internal class NovelBackgroundEditCache(
    private val read: () -> String?,
    private val write: (String) -> Boolean,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var entries by mutableStateOf<Map<String, NovelBackgroundEdit>?>(null)

    @Synchronized
    fun get(uri: String): NovelBackgroundEdit {
        val key = keyOf(uri) ?: return NovelBackgroundEdit()
        return current()[key] ?: NovelBackgroundEdit()
    }

    @Synchronized
    fun save(
        uri: String,
        edit: NovelBackgroundEdit,
    ): Boolean {
        val key = keyOf(uri) ?: return false
        val updated = LinkedHashMap(current())
        updated.remove(key)
        // 清理尚未执行时仍允许保存新图，优先淘汰最早写入的参数。
        if (updated.size >= MAX_IMAGES) updated.remove(updated.keys.first())
        updated[key] = edit.normalized()
        return commit(updated)
    }

    @Synchronized
    fun remove(uri: String) {
        val key = keyOf(uri) ?: return
        val updated = LinkedHashMap(current())
        if (updated.remove(key) != null) commit(updated)
    }

    @Synchronized
    fun retain(paths: List<String>) {
        val keys = paths.mapNotNull(::keyOf).toSet()
        val updated = current().filterKeys { it in keys }
        if (updated.size != current().size) commit(updated)
    }

    private fun current(): Map<String, NovelBackgroundEdit> = entries ?: decode(read()).also { entries = it }

    private fun commit(updated: Map<String, NovelBackgroundEdit>): Boolean {
        val encoded =
            json.encodeToString(
                JsonObject.serializer(),
                JsonObject(updated.mapValues { json.encodeToJsonElement(it.value) }),
            )
        if (!write(encoded)) return false
        entries = updated
        return true
    }

    private fun decode(raw: String?): Map<String, NovelBackgroundEdit> {
        if (raw.isNullOrEmpty() || raw.length > MAX_JSON_LENGTH) return emptyMap()
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return emptyMap()
        val result = linkedMapOf<String, NovelBackgroundEdit>()
        for ((key, value) in obj) {
            if (!isKey(key) || result.size >= MAX_IMAGES) continue
            val edit = runCatching { json.decodeFromJsonElement<NovelBackgroundEdit>(value) }.getOrNull() ?: continue
            result[key] = edit.normalized()
        }
        return result
    }

    private fun keyOf(uri: String): String? {
        // 旧的外部 URI 无稳定私有标识，继续按默认效果显示。
        if (uri.contains("://") && !uri.startsWith("file:///")) return null
        val path = uri.removePrefix("file://")
        val key = path.substringAfterLast('/')
        if (path.substringBeforeLast('/').substringAfterLast('/') != "novel_bg") return null
        return key.takeIf(::isKey)
    }

    private fun isKey(key: String): Boolean = key == "background.img" || UUID_KEY.matches(key)

    private companion object {
        const val MAX_IMAGES = 6
        const val MAX_JSON_LENGTH = 4096
        val UUID_KEY = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    }
}
