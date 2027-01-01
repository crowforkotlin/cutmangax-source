package com.crow.module_home.ui.compose

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class SearchTimeKey(
    val tab: Int,
    val path: String,
)

internal data class SearchTime(
    val text: String,
    val millis: Long,
)

internal fun parseSearchTime(value: String?): SearchTime? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val pattern =
        when (text.length) {
            10 -> "yyyy-MM-dd"
            19 -> "yyyy-MM-dd HH:mm:ss"
            else -> return null
        }
    val format =
        SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
    val position = ParsePosition(0)
    val parsed = format.parse(text, position) ?: return null
    return SearchTime(text, parsed.time).takeIf { position.index == text.length }
}

/** 已返回空值也代表已检查，未查询项不得进入结果映射。 */
internal fun knownSearchTimes(
    keys: List<SearchTimeKey>,
    stored: Map<SearchTimeKey, SearchTime?>,
    cached: (SearchTimeKey) -> SearchTime?,
): Map<SearchTimeKey, SearchTime?> =
    buildMap {
        for (key in keys) {
            if (key in stored) {
                put(key, stored[key])
            } else {
                cached(key)?.let { put(key, it) }
            }
        }
    }

internal class SearchTimeCache(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val values = LinkedHashMap<SearchTimeKey, Pair<Long, SearchTime>>(16, 0.75f, true)

    @Synchronized
    fun get(key: SearchTimeKey): SearchTime? {
        val entry = values[key] ?: return null
        if (now() - entry.first >= 300_000L) {
            values.remove(key)
            return null
        }
        return entry.second
    }

    @Synchronized
    fun put(
        key: SearchTimeKey,
        time: SearchTime,
    ) {
        values[key] = now() to time
        while (values.size > 128) values.remove(values.keys.first())
    }
}

internal data class SearchTimeBatchResult(
    val completed: Map<SearchTimeKey, SearchTime?>,
    val failed: Boolean,
)

internal data class SearchTimeBatch(
    val request: SearchRequest,
    val keys: List<SearchTimeKey>,
)

internal data class SearchTimeProgress(
    val checked: Int,
    val available: Int,
    val loaded: Int,
    val loading: Boolean,
    val failed: Boolean,
)

/** 两个工作协程共享批次游标，发生错误后不再领取新条目。 */
internal suspend fun fetchSearchTimes(
    keys: List<SearchTimeKey>,
    cache: SearchTimeCache,
    fetch: suspend (SearchTimeKey) -> String?,
): SearchTimeBatchResult =
    coroutineScope {
        val completed = mutableMapOf<SearchTimeKey, SearchTime?>()
        val pending = keys.distinct().take(10).iterator()
        var failed = false
        val workers =
            List(2) {
                launch(Dispatchers.IO) {
                    while (true) {
                        val key =
                            synchronized(pending) {
                                if (failed || !pending.hasNext()) null else pending.next()
                            } ?: break
                        try {
                            val time = cache.get(key) ?: parseSearchTime(fetch(key))?.also { cache.put(key, it) }
                            synchronized(completed) { completed[key] = time }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: HttpException) {
                            if (error.code() == 404) {
                                synchronized(completed) { completed[key] = null }
                            } else {
                                synchronized(pending) { failed = true }
                            }
                        } catch (_: Exception) {
                            synchronized(pending) { failed = true }
                        }
                    }
                }
            }
        workers.joinAll()
        SearchTimeBatchResult(completed.toMap(), failed)
    }
