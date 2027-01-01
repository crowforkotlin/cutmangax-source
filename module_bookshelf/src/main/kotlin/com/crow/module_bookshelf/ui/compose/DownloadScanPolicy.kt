package com.crow.module_bookshelf.ui.compose

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

internal fun shouldScanDownloads(
    active: Boolean,
    loggedIn: Boolean,
    filter: BookshelfFilter,
): Boolean = active && loggedIn && filter == BookshelfFilter.DOWNLOADED

internal data class DownloadedFilterState(
    val matchedKeys: Set<String> = emptySet(),
    val hasResult: Boolean = false,
    val scanning: Boolean = false,
    val failed: Boolean = false,
) {
    val pending: Boolean get() = scanning || (!hasResult && !failed)

    fun start(): DownloadedFilterState = copy(scanning = true, failed = false)

    fun cancel(): DownloadedFilterState = copy(scanning = false)

    fun fail(): DownloadedFilterState = copy(scanning = false, failed = true)

    fun complete(keys: Set<String>): DownloadedFilterState = DownloadedFilterState(keys, hasResult = true)
}

internal suspend fun <T> collectDownloadScans(
    candidates: Flow<T>,
    triggers: (T) -> Flow<Unit>,
    scan: suspend (T) -> Unit,
) {
    candidates.collectLatest { current ->
        triggers(current).collectLatest { scan(current) }
    }
}
