package com.crow.module_main.ui.compose.settings

import com.crow.module_main.R
import com.crow.module_main.backup.RestorePointException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestorePointErrorResourceTest {
    @Test
    fun mapsRestorePointFailuresToSafeResources() {
        assertEquals(
            R.string.restore_point_failed_omitted,
            restorePointErrorResource(RestorePointException(RestorePointException.Reason.OMITTED_ASSETS)),
        )
        assertEquals(
            R.string.restore_point_failed_too_large,
            restorePointErrorResource(RestorePointException(RestorePointException.Reason.TOO_LARGE)),
        )
        assertEquals(
            R.string.restore_point_failed_invalid,
            restorePointErrorResource(RestorePointException(RestorePointException.Reason.INVALID)),
        )
        assertEquals(
            R.string.restore_point_failed,
            restorePointErrorResource(RestorePointException(RestorePointException.Reason.IO)),
        )
        assertEquals(
            R.string.restore_point_failed,
            restorePointErrorResource(IllegalStateException("unexpected")),
        )
    }

    @Test
    fun exposesReadFailureAndUnavailableResources() {
        val fallback = R.string.restore_point_failed
        val readFailed = R.string.restore_point_read_failed
        val unavailable = R.string.restore_point_unavailable
        assertTrue(readFailed != 0)
        assertTrue(unavailable != 0)
        assertTrue(readFailed != fallback)
        assertTrue(unavailable != fallback)
        assertTrue(readFailed != unavailable)
    }
}
