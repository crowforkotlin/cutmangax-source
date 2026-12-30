package com.crow.module_main.ui.compose.history

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class CloudScanEnd {
    EMPTY,
    REPEATED_PAGE,
    LIMIT,
}

/** 仅保留当前搜索，返回详情页时可恢复结果。 */
internal class CloudHistoryMemory<T> {
    private var owner: String? = null
    private var credential: String? = null
    private var query: String? = null
    private var snapshot = CloudHistoryScan<T>()

    fun load(
        account: String,
        token: String,
        text: String,
    ): CloudHistoryScan<T> {
        if (owner != account || credential != token || query != text) {
            owner = account
            credential = token
            query = text
            snapshot = CloudHistoryScan()
        }
        return snapshot
    }
}

/** 分页只保留匹配项和已见键，避免将整份历史重复存入内存。 */
internal class CloudHistoryScan<T> {
    var offset = 0
        private set
    var pages = 0
        private set
    private val found = mutableListOf<T>()
    private val visited = mutableSetOf<String>()
    val matches: List<T> get() = found
    val seen: Set<String> get() = visited
    var end: CloudScanEnd? = null
        private set

    fun advance(
        page: List<T>,
        limit: Int,
        key: (T) -> String,
        matchesQuery: (T) -> Boolean,
        maxPages: Int = 1000,
    ): CloudHistoryScan<T> {
        require(limit > 0 && maxPages > 0)
        require(page.size <= limit) { "History page exceeds requested limit" }
        if (end != null) return this
        if (page.isEmpty()) {
            end = CloudScanEnd.EMPTY
            return this
        }
        var added = false
        page.forEach { item ->
            if (visited.add(key(item))) {
                added = true
                if (matchesQuery(item)) found.add(item)
            }
        }
        if (!added) {
            end = CloudScanEnd.REPEATED_PAGE
            return this
        }
        offset += page.size
        pages++
        if (pages >= maxPages) end = CloudScanEnd.LIMIT
        return this
    }
}

/** 请求失败时由调用方保留最后一次已发布的扫描状态，续查从该偏移开始。 */
internal suspend fun <T> runCloudHistoryScan(
    initial: CloudHistoryScan<T>,
    limit: Int,
    fetch: suspend (Int) -> List<T>,
    key: (T) -> String,
    matches: (T) -> Boolean,
    onPage: (CloudHistoryScan<T>) -> Unit,
    pause: suspend () -> Unit,
    isCurrent: () -> Boolean = { true },
) {
    var scan = initial
    while (scan.end == null) {
        currentCoroutineContext().ensureActive()
        val page = fetch(scan.offset)
        currentCoroutineContext().ensureActive()
        require(page.size <= limit) { "History page exceeds requested limit" }
        val prepared = withContext(Dispatchers.Default) { page.associateWith(matches) }
        currentCoroutineContext().ensureActive()
        if (!isCurrent()) throw CancellationException()
        scan = scan.advance(page, limit, key, { prepared[it] == true })
        onPage(scan)
        if (scan.end == null) pause()
    }
}
