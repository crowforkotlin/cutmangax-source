package com.crow.module_main.ui.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateStatusTest {
    private val target = UpdateTarget("https://example.com/update.apk", 5L, null)

    @Test
    fun estimateIsAnImmutableSnapshotAndIsClearedForVerification() {
        val sampler = UpdateTransferSampler()
        sampler.sample(0L, 4000L, 0L)
        assertNull(target.downloadingStatus(0L, 4000L, sampler).estimate)
        sampler.sample(1000L, 4000L, 1000L)
        val status = target.downloadingStatus(1000L, 4000L, sampler)
        assertNotNull(status.estimate)
        assertEquals(UpdateTransferEstimate(1000.0, 3L), status.estimate)
        sampler.sample(2000L, 4000L, 2000L)
        assertEquals(UpdateTransferEstimate(1000.0, 3L), status.estimate)
        sampler.sample(4000L, 4000L, 3000L)
        assertNull(target.downloadingStatus(4000L, 4000L, sampler).estimate)
    }

    @Test
    fun unknownTotalShowsSpeedWithoutPretendingToKnowTimeOrPercent() {
        val sampler = UpdateTransferSampler()
        sampler.sample(0L, -1L, 0L)
        sampler.sample(2048L, -1L, 1000L)
        val state = target.downloadingStatus(2048L, -1L, sampler)
        assertEquals(UpdateTransferEstimate(2048.0, -1L), state.estimate)
        assertNull(state.percent)
        sampler.sample(4096L, 8192L, 1500L)
        val known = target.downloadingStatus(4096L, 8192L, sampler)
        assertNull(known.estimate)
        assertEquals(50, known.percent)
    }

    @Test
    fun equalSnapshotsDoNotRequireAnotherRebind() {
        val status = UpdateStatus(target, UpdateStage.DOWNLOADING, 1000L, 4000L, UpdateTransferEstimate(1000.0, 3L))
        assertEquals(status, status.copy())
        assertNull(status.copy(stage = UpdateStage.FAILED, estimate = null).estimate)
        assertNull(UpdateStatus(target, UpdateStage.READY).estimate)
    }
}
