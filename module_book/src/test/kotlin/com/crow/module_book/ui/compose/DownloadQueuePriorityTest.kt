package com.crow.module_book.ui.compose

import com.crow.mangax.tools.download.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 队列优先按钮的宽度边界与排序规则回归测试。 */
class DownloadQueuePriorityTest {
    private data class QueueEntry(
        val label: String,
        val status: DownloadStatus,
        val priority: Boolean,
        val enqueuedAt: Long,
    )

    private val comparator =
        Comparator<QueueEntry> { left, right ->
            compareDownloadQueueOrder(
                leftStatus = left.status,
                leftPriority = left.priority,
                leftEnqueuedAt = left.enqueuedAt,
                rightStatus = right.status,
                rightPriority = right.priority,
                rightEnqueuedAt = right.enqueuedAt,
            )
        }

    private fun List<QueueEntry>.sortedLabels(): List<String> = sortedWith(comparator).map { it.label }

    @Test
    fun twoButtonInlineThresholdKeepsExistingBoundary() {
        assertTrue(shouldStackQueueActions(299.9f, 1f))
        assertFalse(shouldStackQueueActions(300f, 1f))
        assertFalse(shouldStackQueueActions(360f, 1f))
        assertFalse(shouldStackQueueActions(300f, 1f, hasPriorityAction = false))
    }

    @Test
    fun threeButtonInlineThresholdAddsRoomForPriorityIcon() {
        assertTrue(shouldStackQueueActions(300f, 1f, hasPriorityAction = true))
        assertTrue(shouldStackQueueActions(359.9f, 1f, hasPriorityAction = true))
        assertFalse(shouldStackQueueActions(360f, 1f, hasPriorityAction = true))
    }

    @Test
    fun fontScaleRaisesBothButtonThresholds() {
        assertTrue(shouldStackQueueActions(449.9f, 1.5f))
        assertFalse(shouldStackQueueActions(450f, 1.5f))
        assertTrue(shouldStackQueueActions(539.9f, 1.5f, hasPriorityAction = true))
        assertFalse(shouldStackQueueActions(540f, 1.5f, hasPriorityAction = true))
        assertFalse(shouldStackQueueActions(300f, 0.5f))
        assertFalse(shouldStackQueueActions(360f, 0.5f, hasPriorityAction = true))
    }

    @Test
    fun invalidWidthOrFontScaleKeepsSafeStackingBoundary() {
        assertTrue(shouldStackQueueActions(Float.NaN, 1f))
        assertTrue(shouldStackQueueActions(Float.POSITIVE_INFINITY, 1f))
        assertTrue(shouldStackQueueActions(0f, 1f))
        assertTrue(shouldStackQueueActions(-1f, 1f, hasPriorityAction = true))
        assertTrue(shouldStackQueueActions(359f, Float.NaN, hasPriorityAction = true))
        assertFalse(shouldStackQueueActions(360f, Float.NaN, hasPriorityAction = true))
        assertFalse(shouldStackQueueActions(300f, Float.POSITIVE_INFINITY))
    }

    @Test
    fun queuedPriorityItemsMoveBeforeNormalItemsWithinStatusGroup() {
        val entries =
            listOf(
                QueueEntry("normal-old", DownloadStatus.QUEUED, false, 10L),
                QueueEntry("priority-new", DownloadStatus.QUEUED, true, 30L),
                QueueEntry("normal-new", DownloadStatus.QUEUED, false, 20L),
                QueueEntry("priority-old", DownloadStatus.QUEUED, true, 5L),
            )

        assertEquals(
            listOf("priority-old", "priority-new", "normal-old", "normal-new"),
            entries.sortedLabels(),
        )
    }

    @Test
    fun queuedSamePriorityKeepsEnqueuedTimeAndInputOrder() {
        val entries =
            listOf(
                QueueEntry("same-first", DownloadStatus.QUEUED, false, 7L),
                QueueEntry("same-second", DownloadStatus.QUEUED, false, 7L),
                QueueEntry("earlier", DownloadStatus.QUEUED, false, 3L),
            )

        assertEquals(listOf("earlier", "same-first", "same-second"), entries.sortedLabels())
        assertEquals(
            0,
            compareDownloadQueueOrder(
                leftStatus = DownloadStatus.QUEUED,
                leftPriority = false,
                leftEnqueuedAt = 7L,
                rightStatus = DownloadStatus.QUEUED,
                rightPriority = false,
                rightEnqueuedAt = 7L,
            ),
        )
    }

    @Test
    fun queuedPriorityWinsWhenEnqueuedTimeIsEqual() {
        val entries =
            listOf(
                QueueEntry("normal", DownloadStatus.QUEUED, false, 7L),
                QueueEntry("priority", DownloadStatus.QUEUED, true, 7L),
            )

        assertEquals(listOf("priority", "normal"), entries.sortedLabels())
    }

    @Test
    fun priorityOutsideQueuedDoesNotReorderStatusOrTime() {
        val entries =
            listOf(
                QueueEntry("running-priority-new", DownloadStatus.RUNNING, true, 50L),
                QueueEntry("failed-normal-old", DownloadStatus.FAILED, false, 30L),
                QueueEntry("paused-priority-new", DownloadStatus.PAUSED, true, 20L),
                QueueEntry("completed-priority-new", DownloadStatus.COMPLETED, true, 100L),
                QueueEntry("queued-normal-old", DownloadStatus.QUEUED, false, 10L),
                QueueEntry("paused-normal-old", DownloadStatus.PAUSED, false, 5L),
                QueueEntry("running-normal-old", DownloadStatus.RUNNING, false, 10L),
                QueueEntry("queued-priority-new", DownloadStatus.QUEUED, true, 40L),
                QueueEntry("failed-priority-new", DownloadStatus.FAILED, true, 40L),
                QueueEntry("completed-normal-old", DownloadStatus.COMPLETED, false, 90L),
            )

        assertEquals(
            listOf(
                "running-normal-old",
                "running-priority-new",
                "queued-priority-new",
                "queued-normal-old",
                "paused-normal-old",
                "paused-priority-new",
                "failed-normal-old",
                "failed-priority-new",
                "completed-normal-old",
                "completed-priority-new",
            ),
            entries.sortedLabels(),
        )
    }

    @Test
    fun statusGroupsKeepExistingOrderWhenPriorityAndTimeConflict() {
        val entries =
            listOf(
                QueueEntry("completed", DownloadStatus.COMPLETED, true, 1L),
                QueueEntry("failed", DownloadStatus.FAILED, true, 2L),
                QueueEntry("paused", DownloadStatus.PAUSED, true, 3L),
                QueueEntry("queued", DownloadStatus.QUEUED, false, 4L),
                QueueEntry("running", DownloadStatus.RUNNING, false, 5L),
            )

        assertEquals(
            listOf("running", "queued", "paused", "failed", "completed"),
            entries.sortedLabels(),
        )
    }
}
