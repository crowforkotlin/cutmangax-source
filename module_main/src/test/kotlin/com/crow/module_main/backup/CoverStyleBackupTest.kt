package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverStyleBackupTest {
    @Test
    fun oldBackupDefaultsToPoster() {
        val raw = """{"format":"cutmangax-backup","version":1,"appPrefs":{"theme":1}}"""
        assertEquals(
            true,
            BackupCodec
                .decode(raw)
                .getOrThrow()
                .appPrefs.posterCover,
        )
    }

    @Test
    fun classicStyleRoundTrips() {
        val snapshot = BackupSnapshot(exportedAtMillis = 1L, appPrefs = AppPrefsBackup(posterCover = false))
        assertEquals(
            false,
            BackupCodec
                .decode(BackupCodec.encode(snapshot))
                .getOrThrow()
                .appPrefs.posterCover,
        )
    }
}
