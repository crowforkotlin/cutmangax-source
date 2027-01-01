package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderPrefsBackupTest {
    @Test
    fun missingReadingControlsUseCompatibleDefaults() {
        val prefs =
            BackupCodec
                .decode(
                    """{"format":"cutmangax-backup","version":1,"readerPrefs":{"novelFontSize":20}}""",
                ).getOrThrow()
                .readerPrefs
        assertEquals(false, prefs.novelDualHalfPage)
        assertEquals(10, prefs.novelTimedSeconds)
        assertEquals(1, prefs.novelAutoScrollMode)
        assertEquals(28, prefs.novelAutoScrollCustomSpeed)
        assertEquals(20, prefs.novelFontSize)
    }

    @Test
    fun readingControlsRoundTripTogether() {
        val prefs =
            ReaderPrefsBackup(
                novelDualColumn = true,
                novelDualHalfPage = true,
                novelTimedSeconds = 600,
                novelAutoScrollMode = 3,
                novelAutoScrollCustomSpeed = 200,
            )
        val snapshot = BackupSnapshot(exportedAtMillis = 1L, readerPrefs = prefs)
        assertEquals(prefs, BackupCodec.decode(BackupCodec.encode(snapshot)).getOrThrow().readerPrefs)
    }
}
