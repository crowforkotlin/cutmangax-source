package com.crow.module_book.ui.compose

import com.crow.mangax.tools.download.DownloadStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadResidualPreviewTest {
    @Test
    fun activeDownloadStatusOnlyBlocksRunningAndQueued() {
        assertTrue(isActiveDownloadStatus(DownloadStatus.RUNNING))
        assertTrue(isActiveDownloadStatus(DownloadStatus.QUEUED))
        assertFalse(isActiveDownloadStatus(DownloadStatus.PAUSED))
        assertFalse(isActiveDownloadStatus(DownloadStatus.FAILED))
        assertFalse(isActiveDownloadStatus(DownloadStatus.COMPLETED))
    }
}
