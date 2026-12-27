package com.crow.module_book.ui.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelVolumeSwitchTest {
    private val volumeIds = listOf("v1", "v2", "v3", "v4", "v5")

    @Test
    fun adjacentUsesCurrentWhenIdle() {
        assertEquals("v3", resolveAdjacentNovelVolumeId(volumeIds, "v2", null, null, 1))
        assertEquals("v1", resolveAdjacentNovelVolumeId(volumeIds, "v2", null, null, -1))
    }

    @Test
    fun adjacentAdvancesFromActiveTargetAndReversesToCurrent() {
        assertEquals("v4", resolveAdjacentNovelVolumeId(volumeIds, "v2", "v3", null, 1))
        assertEquals("v2", resolveAdjacentNovelVolumeId(volumeIds, "v2", "v3", null, -1))
    }

    @Test
    fun adjacentAdvancesFromPendingTargetFirst() {
        assertEquals("v5", resolveAdjacentNovelVolumeId(volumeIds, "v2", "v3", "v4", 1))
        assertEquals("v3", resolveAdjacentNovelVolumeId(volumeIds, "v2", "v3", "v4", -1))
    }

    @Test
    fun adjacentReversesPendingTargetToCurrent() {
        assertEquals("v2", resolveAdjacentNovelVolumeId(volumeIds, "v2", null, "v3", -1))
    }

    @Test
    fun adjacentIgnoresBlankTargetsAndReturnsNullAtBoundaryOrUnknown() {
        assertEquals("v4", resolveAdjacentNovelVolumeId(volumeIds, "v2", "v3", " ", 1))
        assertNull(resolveAdjacentNovelVolumeId(volumeIds, "v1", null, null, -1))
        assertNull(resolveAdjacentNovelVolumeId(volumeIds, "v5", null, null, 1))
        assertNull(resolveAdjacentNovelVolumeId(volumeIds, "missing", null, null, 1))
    }

    @Test
    fun loadActionIgnoresBlankAndDuplicateRequests() {
        assertEquals(
            NovelVolumeLoadAction.IGNORE,
            decideNovelVolumeLoadAction(" ", "v2", null, null, currentReadable = true),
        )
        assertEquals(
            NovelVolumeLoadAction.IGNORE,
            decideNovelVolumeLoadAction("v2", "v2", null, null, currentReadable = true),
        )
        assertEquals(
            NovelVolumeLoadAction.IGNORE,
            decideNovelVolumeLoadAction("v3", "v2", "v3", null, currentReadable = true),
        )
        assertEquals(
            NovelVolumeLoadAction.IGNORE,
            decideNovelVolumeLoadAction("v4", "v2", "v3", "v4", currentReadable = true),
        )
    }

    @Test
    fun directoryReturningCurrentCancelsActiveOrPendingSwitch() {
        assertEquals(
            NovelVolumeLoadAction.CANCEL_SWITCH,
            decideNovelVolumeLoadAction("v2", "v2", "v3", null, currentReadable = true),
        )
        assertEquals(
            NovelVolumeLoadAction.CANCEL_SWITCH,
            decideNovelVolumeLoadAction("v2", "v2", "v3", "v4", currentReadable = true),
        )
    }

    @Test
    fun directoryPickingActiveTargetClearsPendingTarget() {
        assertEquals(
            NovelVolumeLoadAction.CLEAR_PENDING,
            decideNovelVolumeLoadAction("v3", "v2", "v3", "v4", currentReadable = true),
        )
    }

    @Test
    fun newTargetQueuesAsSinglePendingWhenLoading() {
        assertEquals(
            NovelVolumeLoadAction.QUEUE_PENDING,
            decideNovelVolumeLoadAction("v4", "v2", "v3", null, currentReadable = true),
        )
        assertEquals(
            NovelVolumeLoadAction.QUEUE_PENDING,
            decideNovelVolumeLoadAction("v5", "v2", "v3", "v4", currentReadable = true),
        )
        assertEquals(
            NovelVolumeLoadAction.LOAD_NOW,
            decideNovelVolumeLoadAction("v3", "v2", null, null, currentReadable = true),
        )
    }

    @Test
    fun unreadableCurrentStillLoadsOrSupersedesActiveTarget() {
        assertEquals(
            NovelVolumeLoadAction.LOAD_NOW,
            decideNovelVolumeLoadAction("v2", "v2", null, null, currentReadable = false),
        )
        assertEquals(
            NovelVolumeLoadAction.IGNORE,
            decideNovelVolumeLoadAction("v2", "v2", "v2", null, currentReadable = false),
        )
        assertEquals(
            NovelVolumeLoadAction.CANCEL_AND_LOAD,
            decideNovelVolumeLoadAction("v2", "v2", "v3", null, currentReadable = false),
        )
        assertEquals(
            NovelVolumeLoadAction.CLEAR_PENDING,
            decideNovelVolumeLoadAction("v2", "v2", "v2", "v3", currentReadable = false),
        )
    }

    @Test
    fun supersededResultIsSkippedOnlyForAnotherPendingTarget() {
        assertFalse(isNovelVolumeLoadSuperseded("v3", null))
        assertFalse(isNovelVolumeLoadSuperseded("v3", "v3"))
        assertTrue(isNovelVolumeLoadSuperseded("v3", "v4"))
    }
}
