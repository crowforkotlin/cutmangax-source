package com.crow.module_book.ui.compose

import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class DownloadQueueDisplayOrderTest {
    private fun task(
        key: String,
        status: DownloadStatus = DownloadStatus.QUEUED,
        time: Long = 1L,
        priority: Boolean = false,
    ) = DownloadQueueItem(
        key = key,
        kind = DownloadKind.COMIC,
        bookKey = "book",
        bookName = "book",
        itemId = key,
        itemName = key,
        status = status,
        enqueuedAt = time,
        priority = priority,
    )

    @Test
    fun progressUpdatesReuseOrderAndReadLatestTask() {
        val order = DownloadQueueDisplayOrder()
        val first = task("a", DownloadStatus.RUNNING)
        val second = task("b")
        val initial = mapOf("b" to second, "a" to first)
        val keys = order.keys(initial)
        val updated = initial + ("a" to first.copy(saved = 3, fraction = 0.3f))

        assertEquals(listOf("a", "b"), keys)
        assertSame(keys, order.keys(updated))
        assertEquals(3, updated.getValue(keys.first()).saved)
    }

    @Test
    fun membershipAndSameKeySortChangesReorder() {
        val order = DownloadQueueDisplayOrder()
        val a = task("a", time = 2L)
        val b = task("b", time = 3L)
        val initial = mapOf("a" to a, "b" to b)
        val keys = order.keys(initial)
        val priority = initial + ("b" to b.copy(priority = true))
        assertEquals(listOf("b", "a"), order.keys(priority))
        assertNotSame(keys, order.keys(priority))

        val running = initial + ("b" to b.copy(status = DownloadStatus.RUNNING))
        assertEquals(listOf("b", "a"), order.keys(running))
        val earlier = initial + ("b" to b.copy(enqueuedAt = 1L))
        assertEquals(listOf("b", "a"), order.keys(earlier))
        assertEquals(listOf("c", "a"), order.keys(mapOf("a" to a, "c" to task("c"))))
        assertEquals(listOf("a"), order.keys(mapOf("a" to a)))
        assertEquals(emptyList<String>(), order.keys(emptyMap()))
    }

    @Test
    fun equalSortInputsFollowSnapshotIterationOrder() {
        val order = DownloadQueueDisplayOrder()
        val a = task("a")
        val b = task("b")
        val initial = linkedMapOf("b" to b, "a" to a)
        val keys = order.keys(initial)
        assertEquals(listOf("b", "a"), keys)
        assertSame(keys, order.keys(initial + ("b" to b.copy(saved = 1))))
        assertEquals(listOf("a", "b"), order.keys(linkedMapOf("a" to a, "b" to b)))
    }

    @Test
    fun nonQueuedPriorityChangeDoesNotReorder() {
        val order = DownloadQueueDisplayOrder()
        val a = task("a", DownloadStatus.RUNNING)
        val keys = order.keys(mapOf("a" to a))
        assertSame(keys, order.keys(mapOf("a" to a.copy(priority = true))))
    }
}
