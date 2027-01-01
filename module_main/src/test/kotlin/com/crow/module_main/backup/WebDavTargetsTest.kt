package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavTargetsTest {
    @Test
    fun directoryRequiresUnambiguousHttps() {
        listOf(
            "http://example.com/",
            "https:example.com/",
            "https:///example.com/",
            "https://example.com/a/./b",
            "https://example.com/a/../b",
            "https://example.com/a/%2e/b",
            "https://example.com/a/.%2E/b",
            "https://example.com/a/%2e%2e/b",
            "https://example.com/a%2fb/",
            "https://example.com/a%5Cb/",
            "https://example.com/a%00b/",
            "https://example.com/a%7Fb/",
            "https://example.com/a%/",
            "https://example.com/a%2/",
            "https://example.com/a%GG/",
            "https://example.com/a%FF/",
            "https://user:pass@example.com/",
            "https://@example.com/",
            "https://example.com/?",
            "https://example.com/#",
            "https://example.com/a\\b",
            "https://example.com/a\nb",
        ).forEach { assertNull(it, WebDavTargets.directory(it)) }
        assertEquals(
            "https://example.com/dav/%E4%B8%AD%E6%96%87/",
            WebDavTargets.directory(" https://example.com/dav/中文 ")?.toString(),
        )
    }

    @Test
    fun validEscapesRemainEncodedOnce() {
        val url = "https://example.com/%20/%23/%25/%40/中文/"
        val canonical = "https://example.com/%20/%23/%25/%40/%E4%B8%AD%E6%96%87/"
        assertEquals(canonical, WebDavTargets.directory(url)?.toString())
        assertEquals(
            autoBackupCloudFingerprint(canonical, "user", "manual.json", ""),
            resolveAutoBackupCloudEndpoint(url, "user", "manual.json", "")?.binding,
        )
    }

    @Test
    fun fileNamesStayWithinDirectoryAndSeparateAutomaticUploads() {
        val directory = requireNotNull(WebDavTargets.directory("https://example.com/dav"))
        val name = requireNotNull(WebDavTargets.fileName("我的 备份.json", allowAutomatic = false))
        assertEquals(
            "https://example.com/dav/%E6%88%91%E7%9A%84%20%E5%A4%87%E4%BB%BD.json",
            WebDavTargets.file(directory, name).toString(),
        )
        assertEquals(WebDavConfig.DEFAULT_REMOTE_FILE, WebDavTargets.fileName("", false))
        listOf(".", "..", "../x", "a/b", "a\\b", "a%b", "a?b", "a#b", "a\nb", " x ").forEach {
            assertNull(it, WebDavTargets.fileName(it, false))
            assertNull(it, WebDavTargets.fileName(it, true))
        }
        assertNull(WebDavTargets.fileName(AUTO_BACKUP_CLOUD_REMOTE_FILE.uppercase(), false))
        assertEquals(AUTO_BACKUP_CLOUD_REMOTE_FILE, WebDavTargets.fileName(AUTO_BACKUP_CLOUD_REMOTE_FILE, true))
    }

    @Test
    fun existingCanonicalBindingRemainsStable() {
        val endpoint = requireNotNull(resolveAutoBackupCloudEndpoint("https://example.com/dav", "user", "manual.json", ""))
        assertEquals(autoBackupCloudFingerprint("https://example.com/dav/", "user", "manual.json", ""), endpoint.binding)
        assertFalse(isUnambiguousManualFileName(AUTO_BACKUP_CLOUD_REMOTE_FILE))
        assertTrue(isUnambiguousManualFileName("我的 备份.json"))
        assertNull(resolveAutoBackupCloudEndpoint("https://example.com/dav?", "user", "manual.json", ""))
    }

    @Test
    fun clientSeparatesManualUploadsFromHistoricalDownloads() {
        val directory = "https://example.com/dav/%E4%B8%AD%E6%96%87/"
        val automatic = AUTO_BACKUP_CLOUD_REMOTE_FILE
        assertEquals(
            "${directory}a..b.json",
            WebDavClient.resolveManualUploadUrl(directory, "a..b.json").getOrThrow(),
        )
        assertTrue(WebDavClient.resolveManualUploadUrl(directory, automatic.uppercase()).isFailure)
        assertEquals("${directory}$automatic", WebDavClient.resolveFileUrl(directory, automatic).getOrThrow())
        val rejected = WebDavClient.resolveFileUrl("https://user:secret@example.com/", "backup.json")
        assertTrue(rejected.isFailure)
        assertFalse(
            rejected
                .exceptionOrNull()
                ?.message
                .orEmpty()
                .contains("secret"),
        )
        assertTrue(WebDavClient.resolveManualUploadUrl(directory, "x?secret").isFailure)
    }

    @Test
    fun storageNormalizationPreservesPasswordAndDoesNotRelaxValidation() {
        val original =
            WebDavConfig(
                serverUrl = " https://example.com/dav ",
                username = " user ",
                password = " pass ",
                remoteFileName = "  ",
            )
        val stored =
            WebDavConfig(
                serverUrl = "https://example.com/dav",
                username = "user",
                password = " pass ",
                remoteFileName = WebDavConfig.DEFAULT_REMOTE_FILE,
            )
        assertEquals(stored, normalizeWebDavConfigForStorage(original))
        assertEquals(stored, normalizeWebDavConfigForStorage(stored))
        assertFalse(stored == normalizeWebDavConfigForStorage(original.copy(password = "pass")))
        assertFalse(stored == normalizeWebDavConfigForStorage(original.copy(serverUrl = "https://example.com/dav/")))
        assertTrue(WebDavClient.resolveManualUploadUrl(original.serverUrl, " invalid.json ").isFailure)
        assertTrue(WebDavClient.resolveManualUploadUrl(original.serverUrl, AUTO_BACKUP_CLOUD_REMOTE_FILE).isFailure)
        assertTrue(WebDavClient.resolveManualUploadUrl(original.serverUrl, "../backup.json").isFailure)
    }
}
