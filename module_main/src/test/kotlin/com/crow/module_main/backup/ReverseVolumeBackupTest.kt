package com.crow.module_main.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReverseVolumeBackupTest {
    @Test
    fun roundTripsIndependentDirectionsAndDefaultsOldBackups() {
        for (comic in listOf(false, true)) {
            for (novel in listOf(false, true)) {
                val snapshot =
                    BackupSnapshot(
                        readerPrefs = ReaderPrefsBackup(reverseVolumeKeyPage = comic, novelReverseVolumeKeyPage = novel),
                    )
                val restored = BackupCodec.decode(BackupCodec.encode(snapshot)).getOrThrow().readerPrefs
                assertTrue(restored.reverseVolumeKeyPage == comic)
                assertTrue(restored.novelReverseVolumeKeyPage == novel)
            }
        }
        for (version in listOf(1, 2)) {
            val old =
                BackupCodec
                    .decode("""{"format":"cutmangax-backup","version":$version,"readerPrefs":{"volumeKeyPage":true}}""")
                    .getOrThrow()
                    .readerPrefs
            assertFalse(old.reverseVolumeKeyPage)
            assertFalse(old.novelReverseVolumeKeyPage)
        }
    }

    @Test
    fun rejectsNonBooleanAndDuplicateDirections() {
        for (key in listOf("reverseVolumeKeyPage", "novelReverseVolumeKeyPage")) {
            for (value in listOf("\"true\"", "0", "null", "{}", "[]")) {
                val raw = """{"format":"cutmangax-backup","version":2,"readerPrefs":{"$key":$value}}"""
                assertTrue(BackupCodec.decode(raw).isFailure)
            }
            val duplicate = """{"format":"cutmangax-backup","version":2,"readerPrefs":{"$key":true,"$key":false}}"""
            assertTrue(BackupCodec.decode(duplicate).isFailure)
        }
        val escapedKey = "\\u0072everseVolumeKeyPage"
        val duplicate =
            """{"format":"cutmangax-backup","version":2,"readerPrefs":{"reverseVolumeKeyPage":true,"$escapedKey":false}}"""
        assertTrue(BackupCodec.decode(duplicate).isFailure)
        val escaped =
            """{"format":"cutmangax-backup","version":2,"readerPrefs":{"$escapedKey":true}}"""
        assertTrue(
            BackupCodec
                .decode(escaped)
                .getOrThrow()
                .readerPrefs.reverseVolumeKeyPage,
        )
    }

    @Test
    fun longUnknownKeysDoNotMatchDirectionFields() {
        val unknown = "\\u0072everseVolumeKeyPage" + "x".repeat(200_000)
        val raw =
            """{"format":"cutmangax-backup","version":2,"readerPrefs":{"$unknown":"ignored","novelReverseVolumeKeyPage":true}}"""
        val restored = BackupCodec.decode(raw).getOrThrow().readerPrefs
        assertFalse(restored.reverseVolumeKeyPage)
        assertTrue(restored.novelReverseVolumeKeyPage)
    }
}
