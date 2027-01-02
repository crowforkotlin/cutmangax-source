package com.crow.module_main.ui.compose.settings

import com.crow.module_main.model.config.DownloadUrl
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckTest {
    @Test
    fun missingOrInvalidVersionCannotClaimTheAppIsCurrent() {
        assertEquals(UpdateCheck.FAILED, updateCheckResult(5, null))
        assertEquals(UpdateCheck.FAILED, updateCheckResult(5, UpdateInfo()))
        assertEquals(UpdateCheck.FAILED, updateCheckResult(0, UpdateInfo(latest = Release(versionCode = 6))))
    }

    @Test
    fun installedOrOlderVersionNeedsNoChannels() {
        for (code in listOf(4, 5)) {
            assertEquals(UpdateCheck.CURRENT, updateCheckResult(5, UpdateInfo(latest = Release(versionCode = code))))
        }
    }

    @Test
    fun newVersionOnlyOpensDialogWhenThereIsAUsableChannel() {
        val empty = UpdateInfo(force = true, latest = Release(versionCode = 6))
        val invalid = DownloadUrl(url = " ")
        val direct = DownloadUrl(url = "https://example.org/update.apk", online = true)
        assertEquals(UpdateCheck.NO_CHANNEL, updateCheckResult(5, empty))
        assertEquals(UpdateCheck.NO_CHANNEL, updateCheckResult(5, empty.copy(latest = empty.latest.copy(urls = listOf(invalid)))))
        val release = empty.latest.copy(urls = listOf(invalid, direct))
        assertEquals(UpdateCheck.AVAILABLE, updateCheckResult(5, empty.copy(latest = release)))
        val browser = release.copy(urls = listOf(DownloadUrl(url = "https://example.org/releases")))
        assertEquals(UpdateCheck.AVAILABLE, updateCheckResult(5, UpdateInfo(latest = browser)))
    }
}
