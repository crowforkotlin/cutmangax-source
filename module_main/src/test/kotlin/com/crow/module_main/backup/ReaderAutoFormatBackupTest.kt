package com.crow.module_main.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderAutoFormatBackupTest {
    @Test
    fun oldBackupDefaultsAutoFormatToOff() {
        val raw =
            """{"format":"cutmangax-backup","version":1,"readerPrefs":{"novelFirstLineIndent":true}}"""
        val snapshot = BackupCodec.decode(raw).getOrThrow()
        assertFalse(snapshot.readerPrefs.novelAutoFormat)
    }

    @Test
    fun enabledAutoFormatRoundTrips() {
        val snapshot = BackupSnapshot(readerPrefs = ReaderPrefsBackup(novelAutoFormat = true))
        val restored = BackupCodec.decode(BackupCodec.encode(snapshot)).getOrThrow()
        assertTrue(restored.readerPrefs.novelAutoFormat)
    }
}
