package com.crow.module_main.ui.view

import com.crow.module_main.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class UpdateTransferSamplerTest {
    @Test
    fun resumeBaselineIgnoresExistingBytes() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(50_000L, 100_000L, 1_000L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(51_000L, 100_000L, 2_000L))
        assertTrue(sampler.hasSpeed)
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(49L, sampler.remainingSeconds)
    }

    @Test
    fun throttleLimitsUpdatesButSlowProgressStillEmits() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(0L, 10_000_000L, 0L))
        assertFalse(sampler.sample(500_000L, 10_000_000L, 100L))
        assertFalse(sampler.sample(999_000L, 10_000_000L, 999L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)
        assertTrue(sampler.sample(1_000_000L, 10_000_000L, 1_000L))
        assertEquals(1_000_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(9L, sampler.remainingSeconds)

        val slow = UpdateTransferSampler()
        assertTrue(slow.sample(0L, 1_000_000L, 0L))
        assertTrue(slow.sample(10L, 1_000_000L, 1_000L))
        assertTrue(slow.sample(20L, 1_000_000L, 2_000L))
        assertEquals(10.0, slow.speedBytesPerSecond, 1e-6)
        assertEquals(99_998L, slow.remainingSeconds)
    }

    @Test
    fun regressionAndTotalChangeResetBaseline() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(60_000L, 100_000L, 0L))
        assertTrue(sampler.sample(61_000L, 100_000L, 1_000L))
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)

        assertTrue(sampler.sample(20_000L, 100_000L, 1_200L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(21_000L, 100_000L, 2_200L))
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(79L, sampler.remainingSeconds)

        assertTrue(sampler.sample(22_000L, 200_000L, 2_300L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(23_000L, 200_000L, 3_300L))
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(177L, sampler.remainingSeconds)
    }

    @Test
    fun unknownTotalShowsSpeedWithoutEtaAndResetsWhenKnown() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(1_000L, 0L, 0L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(3_000L, 0L, 1_000L))
        assertTrue(sampler.hasSpeed)
        assertEquals(2_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(3_000L, 10_000L, 1_100L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(4_000L, 10_000L, 2_100L))
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(6L, sampler.remainingSeconds)
    }

    @Test
    fun clockRollbackAndSameTimestampDoNotFakeSpeed() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(0L, 10_000L, 5_000L))
        assertTrue(sampler.sample(1_000L, 10_000L, 4_000L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertFalse(sampler.sample(2_000L, 10_000L, 4_000L))
        assertFalse(sampler.hasSpeed)
        assertTrue(sampler.sample(3_000L, 10_000L, 5_000L))
        assertEquals(2_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(4L, sampler.remainingSeconds)
    }

    @Test
    fun zeroDeltaDoesNotShowZeroSpeedOrEtaBeforeFirstValidSample() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(1_000L, 10_000L, 0L))
        assertFalse(sampler.sample(1_000L, 10_000L, 500L))
        assertTrue(sampler.sample(1_000L, 10_000L, 1_000L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)

        assertTrue(sampler.sample(2_000L, 10_000L, 2_000L))
        assertTrue(sampler.hasSpeed)
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(8L, sampler.remainingSeconds)
    }

    @Test
    fun smoothingAndEtaBoundariesRoundUpWithoutZeroEta() {
        val sampler = UpdateTransferSampler()
        assertTrue(sampler.sample(0L, 10_000_000L, 0L))
        assertTrue(sampler.sample(1_000L, 10_000_000L, 1_000L))
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertTrue(sampler.sample(4_000L, 10_000_000L, 2_000L))
        assertEquals(1_600.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(6_248L, sampler.remainingSeconds)

        assertEquals(1L, etaAfterOneSecond(1_001L, 1_000L))
        assertEquals(59L, etaAfterOneSecond(60_000L, 1_000L))
        assertEquals(60L, etaAfterOneSecond(61_000L, 1_000L))
        assertEquals(3_600L, etaAfterOneSecond(3_601_000L, 1_000L))
        assertEquals(0L, etaAfterOneSecond(1_000L, 1_000L))
    }

    @Test
    fun completionEmitsImmediatelyOnlyOnce() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(0L, 1_000L, 0L))
        assertFalse(sampler.sample(500L, 1_000L, 100L))
        assertTrue(sampler.sample(1_000L, 1_000L, 200L))
        assertEquals(0L, sampler.remainingSeconds)
        assertFalse(sampler.hasSpeed)
        assertEquals(0.0, sampler.speedBytesPerSecond, 0.0)
        assertFalse(sampler.sample(1_000L, 1_000L, 300L))
    }

    @Test
    fun unevenBurstCallbacksWithSameTotalShareWindowSpeed() {
        val smooth = UpdateTransferSampler()
        val burst = UpdateTransferSampler()
        val total = 10_000L

        assertTrue(smooth.sample(0L, total, 0L))
        assertTrue(burst.sample(0L, total, 0L))
        assertFalse(smooth.sample(400L, total, 500L))
        assertFalse(burst.sample(100L, total, 10L))
        assertFalse(burst.sample(600L, total, 990L))
        assertTrue(smooth.sample(1_000L, total, 1_000L))
        assertTrue(burst.sample(1_000L, total, 1_000L))
        assertEquals(1_000.0, smooth.speedBytesPerSecond, 1e-6)
        assertEquals(smooth.speedBytesPerSecond, burst.speedBytesPerSecond, 1e-6)
        assertEquals(9L, smooth.remainingSeconds)
        assertEquals(smooth.remainingSeconds, burst.remainingSeconds)
        assertFalse(burst.sample(1_500L, total, 1_010L))
        assertEquals(1_000.0, burst.speedBytesPerSecond, 1e-6)
        assertEquals(9L, burst.remainingSeconds)
        assertTrue(burst.sample(3_000L, total, 2_000L))
        assertEquals(1_300.0, burst.speedBytesPerSecond, 1e-6)
        assertEquals(6L, burst.remainingSeconds)
    }

    @Test
    fun regressionBelowLatestObservationResetsInsideWindow() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(1_000L, 10_000L, 0L))
        assertFalse(sampler.sample(1_600L, 10_000L, 400L))
        assertTrue(sampler.sample(1_500L, 10_000L, 600L))
        assertFalse(sampler.hasSpeed)
        assertEquals(UpdateTransferSampler.UNKNOWN_REMAINING, sampler.remainingSeconds)
        assertFalse(sampler.sample(2_000L, 10_000L, 1_100L))
        assertFalse(sampler.hasSpeed)
        assertTrue(sampler.sample(2_500L, 10_000L, 1_600L))
        assertEquals(1_000.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(8L, sampler.remainingSeconds)
    }

    @Test
    fun verySlowSpeedUsesBytesUnitInsteadOfZeroKilobytes() {
        val sampler = UpdateTransferSampler()

        assertTrue(sampler.sample(0L, 100_000L, 0L))
        assertTrue(sampler.sample(10L, 100_000L, 1_000L))
        assertEquals(10.0, sampler.speedBytesPerSecond, 1e-6)
        assertEquals(9_999L, sampler.remainingSeconds)

        val (speedRes, speedValue) = speedDisplay(sampler.speedBytesPerSecond)
        assertEquals(R.string.main_update_speed_b, speedRes)
        assertEquals("10.0", String.format(Locale.US, "%.1f", speedValue))
        val (tinyRes, tinyValue) = speedDisplay(0.001)
        assertEquals(R.string.main_update_speed_b, tinyRes)
        assertEquals("0.1", String.format(Locale.US, "%.1f", tinyValue))
        assertEquals(R.string.main_update_speed_kb, speedDisplay(1024.0).first)
        assertEquals(R.string.main_update_speed_mb, speedDisplay(1048576.0).first)
    }

    private fun etaAfterOneSecond(
        total: Long,
        bytes: Long,
    ): Long {
        val sampler = UpdateTransferSampler()
        sampler.sample(0L, total, 0L)
        sampler.sample(bytes, total, 1_000L)
        return sampler.remainingSeconds
    }
}
