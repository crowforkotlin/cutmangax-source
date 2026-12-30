package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupCloudTest {
    private val url = "https://dav.example.com/backup"
    private val user = "reader"
    private val manual = "manual-backup.json"

    @Test
    fun manualFileNameRejectsAmbiguousNamesAndCaseAlias() {
        val invalid =
            listOf(
                "",
                ".",
                "..",
                " manual.json ",
                "a%b",
                "a?b",
                "a#b",
                "a/b",
                "a\\b",
                "cutmangax-auto-backup.json",
                "CUTMANGAX-AUTO-BACKUP.JSON",
            )
        invalid.forEach { name ->
            assertFalse(name, isUnambiguousManualFileName(name))
        }
        assertTrue(isUnambiguousManualFileName(manual))
    }

    @Test
    fun endpointRequiresHttpsWithoutUserInfoQueryOrFragment() {
        assertNull(resolveAutoBackupCloudEndpoint("http://dav.example.com/backup", user, manual, ""))
        assertNull(
            resolveAutoBackupCloudEndpoint("https://a:b@dav.example.com/backup", user, manual, ""),
        )
        assertNull(
            resolveAutoBackupCloudEndpoint("https://dav.example.com/backup?x=1", user, manual, ""),
        )
        assertNull(
            resolveAutoBackupCloudEndpoint("https://dav.example.com/backup#top", user, manual, ""),
        )
        assertNull(
            resolveAutoBackupCloudEndpoint(url, user, "CUTMANGAX-AUTO-BACKUP.JSON", ""),
        )
        val endpoint = resolveAutoBackupCloudEndpoint(url, user, manual, "")
        assertNotNull(endpoint)
        assertEquals("dav.example.com", endpoint?.host)
        assertEquals(64, endpoint?.binding?.length)
    }

    @Test
    fun fingerprintIsStableHexAndChangesWithEveryBoundField() {
        val canonical = "https://dav.example.com/backup/"
        val base = autoBackupCloudFingerprint(canonical, user, manual, "")
        assertEquals(base, autoBackupCloudFingerprint(canonical, user, manual, ""))
        assertTrue(base.matches(Regex("[0-9a-f]{64}")))
        val variants =
            listOf(
                autoBackupCloudFingerprint("https://other.example.com/backup/", user, manual, ""),
                autoBackupCloudFingerprint(canonical, "other", manual, ""),
                autoBackupCloudFingerprint(canonical, user, "other.json", ""),
                autoBackupCloudFingerprint(canonical, user, manual, "visitor"),
            )
        variants.forEach { assertNotEquals(base, it) }
        assertFalse(base.contains(user))
        assertFalse(base.contains(manual))
        assertFalse(base.contains("dav.example.com"))
    }

    @Test
    fun stateDefaultsOffAndTracksBoundAuthorization() {
        val endpoint = AutoBackupCloudEndpoint("dav.example.com", "bound-a")
        val empty = AutoBackupCloudRecord(false, null, AutoBackupCloudStatus.NONE, 0L)
        val defaultState = resolveAutoBackupCloudState(empty, endpoint)
        assertEquals(
            AutoBackupCloudState(
                enabled = false,
                host = "dav.example.com",
                status = AutoBackupCloudStatus.NONE,
                timestamp = 0L,
                binding = "bound-a",
            ),
            defaultState,
        )

        val enabled = AutoBackupCloudRecord(true, "bound-a", AutoBackupCloudStatus.SUCCESS, 123L)
        assertTrue(resolveAutoBackupCloudState(enabled, endpoint).enabled)

        val changed = resolveAutoBackupCloudState(enabled, endpoint.copy(binding = "bound-b"))
        assertFalse(changed.enabled)
        assertEquals(AutoBackupCloudStatus.CONFIG_CHANGED, changed.status)
        assertEquals("bound-b", changed.binding)
        assertEquals(123L, changed.timestamp)

        val invalid = resolveAutoBackupCloudState(enabled, null)
        assertFalse(invalid.enabled)
        assertNull(invalid.host)
        assertEquals(AutoBackupCloudStatus.CONFIG_CHANGED, invalid.status)
        assertEquals("", invalid.binding)
    }

    @Test
    fun changedStatusStaysInvalidUntilExplicitEnable() {
        val endpoint = AutoBackupCloudEndpoint("dav.example.com", "bound-a")
        val invalidated =
            AutoBackupCloudRecord(false, "bound-a", AutoBackupCloudStatus.CONFIG_CHANGED, 123L)
        val state = resolveAutoBackupCloudState(invalidated, endpoint)
        assertFalse(state.enabled)
        assertEquals(AutoBackupCloudStatus.CONFIG_CHANGED, state.status)
        assertEquals(123L, state.timestamp)
    }

    @Test
    fun unchangedDisabledConfigKeepsResultWithoutEnabling() {
        val endpoint = AutoBackupCloudEndpoint("dav.example.com", "bound-a")
        val failed = AutoBackupCloudRecord(false, "bound-a", AutoBackupCloudStatus.FAILED, 99L)
        val state = resolveAutoBackupCloudState(failed, endpoint)
        assertFalse(state.enabled)
        assertEquals(AutoBackupCloudStatus.FAILED, state.status)
        assertEquals(99L, state.timestamp)
        assertEquals("dav.example.com", state.host)
    }
}
