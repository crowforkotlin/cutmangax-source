package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkViewBackupTest {
    @Test
    fun oldBackupKeepsLocalViewPreference() {
        val raw = """{"format":"cutmangax-backup","version":1,"appPrefs":{"theme":1}}"""
        assertNull(
            BackupCodec
                .decode(raw)
                .getOrThrow()
                .appPrefs.workListMask,
        )
    }

    @Test
    fun viewMaskRoundTrips() {
        val prefs = AppPrefsBackup(workListMask = 0x21)
        val snapshot = BackupSnapshot(exportedAtMillis = 1L, appPrefs = prefs)
        assertEquals(
            0x21,
            BackupCodec
                .decode(BackupCodec.encode(snapshot))
                .getOrThrow()
                .appPrefs.workListMask,
        )
    }
}
