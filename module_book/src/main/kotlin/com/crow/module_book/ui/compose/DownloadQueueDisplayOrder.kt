package com.crow.module_book.ui.compose

import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus

/**
 * 队列进度频繁变化时复用展示顺序，任务内容始终由最新快照读取。
 * 同排序条件的任务沿用快照遍历顺序。
 */
internal class DownloadQueueDisplayOrder {
    private var previous: Map<String, DownloadQueueItem>? = null
    private var orderedKeys: List<String> = emptyList()

    fun keys(items: Map<String, DownloadQueueItem>): List<String> {
        val old = previous
        if (old === items) return orderedKeys
        if (old == null || !sameOrderInputs(old, items)) {
            orderedKeys =
                items.entries
                    .sortedWith { left, right ->
                        val a = left.value
                        val b = right.value
                        compareDownloadQueueOrder(a.status, a.priority, a.enqueuedAt, b.status, b.priority, b.enqueuedAt)
                    }.map { it.key }
        }
        previous = items
        return orderedKeys
    }

    private fun sameOrderInputs(
        old: Map<String, DownloadQueueItem>,
        items: Map<String, DownloadQueueItem>,
    ): Boolean {
        if (old.size != items.size) return false
        val oldEntries = old.entries.iterator()
        val entries = items.entries.iterator()
        while (oldEntries.hasNext() && entries.hasNext()) {
            val before = oldEntries.next()
            val after = entries.next()
            if (before.key != after.key) return false
            val a = before.value
            val b = after.value
            if (a.status != b.status || a.enqueuedAt != b.enqueuedAt) return false
            if (a.status == DownloadStatus.QUEUED && a.priority != b.priority) return false
        }
        return true
    }
}
