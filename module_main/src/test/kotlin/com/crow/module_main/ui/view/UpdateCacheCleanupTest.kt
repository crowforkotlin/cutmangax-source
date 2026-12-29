package com.crow.module_main.ui.view

import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Properties

class UpdateCacheCleanupTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val payload = byteArrayOf(1, 2, 3, 4)

    private fun validId(version: Long): String = "$version-" + "a".repeat(64)

    private fun apksDir(): File = File(temp.root, UPDATE_CACHE_DIRECTORY).apply { mkdirs() }

    private fun writeApk(directory: File): File = File(directory, UPDATE_APK_NAME).apply { writeBytes(payload) }

    private fun writeProperties(
        file: File,
        id: String?,
        size: String?,
    ) {
        val values = Properties()
        id?.let { values.setProperty(UPDATE_ID_KEY, it) }
        size?.let { values.setProperty(UPDATE_SIZE_KEY, it) }
        file.outputStream().use { values.store(it, null) }
    }

    private fun writeMetadata(
        directory: File,
        id: String?,
        size: String?,
    ) = writeProperties(File(directory, UPDATE_METADATA_NAME), id, size)

    private fun cleanup(
        directory: File,
        installedVersion: Long = 5L,
        mutex: Mutex = Mutex(),
        verify: (File, Long) -> Boolean = { _, _ -> true },
    ) {
        UpdateCacheCleanup.cleanup(directory, installedVersion, verify, mutex)
    }

    private fun createSymlink(
        link: File,
        target: File,
    ): Boolean =
        try {
            Files.createSymbolicLink(link.toPath(), target.toPath())
            true
        } catch (_: UnsupportedOperationException) {
            false
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }

    @Test
    fun sameVersionCacheIsRemoved() {
        val directory = apksDir()
        val apk = writeApk(directory)
        writeMetadata(directory, validId(5L), payload.size.toString())
        var verifiedFile: File? = null
        var verifiedVersion = 0L
        val mutex = Mutex()
        cleanup(directory, 5L, mutex = mutex) { file, version ->
            verifiedFile = file
            verifiedVersion = version
            true
        }
        assertEquals(apk, verifiedFile)
        assertEquals(5L, verifiedVersion)
        assertFalse(apk.exists())
        assertFalse(File(directory, UPDATE_METADATA_NAME).exists())
        assertTrue(mutex.tryLock())
        mutex.unlock()
    }

    @Test
    fun olderVersionCacheIsRemoved() {
        val directory = apksDir()
        val apk = writeApk(directory)
        writeMetadata(directory, validId(4L), payload.size.toString())
        var verifiedVersion = 0L
        cleanup(directory, 5L) { _, version ->
            verifiedVersion = version
            true
        }
        assertEquals(4L, verifiedVersion)
        assertFalse(apk.exists())
        assertFalse(File(directory, UPDATE_METADATA_NAME).exists())
    }

    @Test
    fun newerPendingUpdateIsKept() {
        val directory = apksDir()
        val apk = writeApk(directory)
        val metadata = File(directory, UPDATE_METADATA_NAME)
        writeMetadata(directory, validId(6L), payload.size.toString())
        var verified = false
        cleanup(directory, 5L) { _, _ ->
            verified = true
            true
        }
        assertFalse(verified)
        assertTrue(apk.exists())
        assertTrue(metadata.exists())
    }

    @Test
    fun invalidMetadataIsKept() {
        val directory = apksDir()
        val apk = writeApk(directory)
        val metadata = File(directory, UPDATE_METADATA_NAME)
        val cases =
            listOf(
                null to payload.size.toString(),
                "5-" + "a".repeat(63) to payload.size.toString(),
                "5-" + "g".repeat(64) to payload.size.toString(),
                "0-" + "a".repeat(64) to payload.size.toString(),
                "05-" + "a".repeat(64) to payload.size.toString(),
                validId(5L) + "-extra" to payload.size.toString(),
                validId(5L) to null,
                validId(5L) to "abc",
                validId(5L) to "0",
                validId(5L) to "-1",
                validId(5L) to (payload.size + 1).toString(),
            )
        cases.forEachIndexed { index, (id, size) ->
            writeMetadata(directory, id, size)
            var verified = false
            cleanup(directory, 5L) { _, _ ->
                verified = true
                true
            }
            assertTrue("case $index apk", apk.exists())
            assertTrue("case $index metadata", metadata.exists())
            assertFalse("case $index verify", verified)
        }

        metadata.writeText("id=\\uZZZZ")
        var verified = false
        cleanup(directory, 5L) { _, _ ->
            verified = true
            true
        }
        assertTrue(apk.exists())
        assertTrue(metadata.exists())
        assertFalse(verified)
    }

    @Test
    fun oversizedMetadataIsKeptEvenWhenValid() {
        val directory = apksDir()
        val apk = writeApk(directory)
        val metadata = File(directory, UPDATE_METADATA_NAME)
        writeMetadata(directory, validId(5L), payload.size.toString())
        metadata.appendText("#" + "x".repeat(UPDATE_METADATA_MAX_BYTES.toInt()) + "\n")
        assertTrue(metadata.length() > UPDATE_METADATA_MAX_BYTES)
        var verified = false
        cleanup(directory, 5L) { _, _ ->
            verified = true
            true
        }
        assertTrue(apk.exists())
        assertTrue(metadata.exists())
        assertFalse(verified)
    }

    @Test
    fun verificationFailureOrExceptionKeepsFiles() {
        val directory = apksDir()
        val apk = writeApk(directory)
        val metadata = File(directory, UPDATE_METADATA_NAME)
        writeMetadata(directory, validId(5L), payload.size.toString())

        cleanup(directory, 5L) { _, _ -> false }
        assertTrue(apk.exists())
        assertTrue(metadata.exists())

        val mutex = Mutex()
        cleanup(directory, 5L, mutex = mutex) { _, _ -> throw IllegalStateException("verify failed") }
        assertTrue(apk.exists())
        assertTrue(metadata.exists())
        assertTrue(mutex.tryLock())
        mutex.unlock()
    }

    @Test
    fun busyWriterSkipsCleanup() {
        val directory = apksDir()
        val apk = writeApk(directory)
        val metadata = File(directory, UPDATE_METADATA_NAME)
        writeMetadata(directory, validId(5L), payload.size.toString())
        val mutex = Mutex()
        assertTrue(mutex.tryLock())
        var verified = false
        cleanup(directory, 5L, mutex = mutex) { _, _ ->
            verified = true
            true
        }
        assertFalse(verified)
        assertTrue(apk.exists())
        assertTrue(metadata.exists())
        mutex.unlock()

        cleanup(directory, 5L, mutex = mutex)
        assertFalse(apk.exists())
        assertFalse(metadata.exists())
    }

    @Test
    fun unrelatedFilesAndSplitsAreUntouched() {
        val directory = apksDir()
        val apk = writeApk(directory)
        writeMetadata(directory, validId(5L), payload.size.toString())
        val others =
            listOf(
                "cutmangax.apk.split" to "split",
                "base.apk" to "base",
                "update.properties.tmp" to "tmp",
                "other.txt" to "other",
            ).map { (name, content) ->
                File(directory, name).apply { writeText(content) } to content
            }
        val nested = File(directory, "nested").apply { mkdirs() }
        val nestedApk = File(nested, UPDATE_APK_NAME).apply { writeBytes(payload) }

        cleanup(directory, 5L)

        assertFalse(apk.exists())
        assertFalse(File(directory, UPDATE_METADATA_NAME).exists())
        others.forEach { (file, content) ->
            assertTrue(file.exists())
            assertEquals(content, file.readText())
        }
        assertTrue(nestedApk.exists())
    }

    @Test
    fun missingCacheFilesArePreserved() {
        val missingDirectory = File(temp.newFolder("missing-dir"), UPDATE_CACHE_DIRECTORY)
        var verified = false
        cleanup(missingDirectory, 5L) { _, _ ->
            verified = true
            true
        }
        assertFalse(verified)
        assertFalse(missingDirectory.exists())

        val apkOnly = File(temp.newFolder("apk-only"), UPDATE_CACHE_DIRECTORY).apply { mkdirs() }
        val apk = writeApk(apkOnly)
        cleanup(apkOnly, 5L)
        assertTrue(apk.exists())

        val metadataOnly = File(temp.newFolder("metadata-only"), UPDATE_CACHE_DIRECTORY).apply { mkdirs() }
        val metadata = File(metadataOnly, UPDATE_METADATA_NAME)
        writeMetadata(metadataOnly, validId(5L), payload.size.toString())
        cleanup(metadataOnly, 5L)
        assertTrue(metadata.exists())
    }

    @Test
    fun symlinkedEntriesArePreservedWhenSupported() {
        val apkTarget = File(temp.root, "outside.apk").apply { writeBytes(payload) }
        val apkDirectory = File(temp.newFolder("symlink-apk"), UPDATE_CACHE_DIRECTORY).apply { mkdirs() }
        writeMetadata(apkDirectory, validId(5L), payload.size.toString())
        val apkLink = File(apkDirectory, UPDATE_APK_NAME)
        assumeTrue("symlink unavailable", createSymlink(apkLink, apkTarget))
        var verified = false
        cleanup(apkDirectory, 5L) { _, _ ->
            verified = true
            true
        }
        assertTrue(Files.isSymbolicLink(apkLink.toPath()))
        assertTrue(apkTarget.exists())
        assertTrue(File(apkDirectory, UPDATE_METADATA_NAME).exists())
        assertFalse(verified)

        val metadataTarget = File(temp.root, "outside.properties")
        writeProperties(metadataTarget, validId(5L), payload.size.toString())
        val metadataDirectory = File(temp.newFolder("symlink-metadata"), UPDATE_CACHE_DIRECTORY).apply { mkdirs() }
        val apk = writeApk(metadataDirectory)
        val metadataLink = File(metadataDirectory, UPDATE_METADATA_NAME)
        assumeTrue("symlink unavailable", createSymlink(metadataLink, metadataTarget))
        verified = false
        cleanup(metadataDirectory, 5L) { _, _ ->
            verified = true
            true
        }
        assertTrue(apk.exists())
        assertTrue(Files.isSymbolicLink(metadataLink.toPath()))
        assertTrue(metadataTarget.exists())
        assertFalse(verified)

        val realDirectory = File(temp.root, "real-apks").apply { mkdirs() }
        val realApk = writeApk(realDirectory)
        writeMetadata(realDirectory, validId(5L), payload.size.toString())
        val linkRoot = temp.newFolder("symlink-dir")
        val directoryLink = File(linkRoot, UPDATE_CACHE_DIRECTORY)
        assumeTrue("symlink unavailable", createSymlink(directoryLink, realDirectory))
        verified = false
        cleanup(directoryLink, 5L) { _, _ ->
            verified = true
            true
        }
        assertTrue(Files.isSymbolicLink(directoryLink.toPath()))
        assertTrue(realApk.exists())
        assertTrue(File(realDirectory, UPDATE_METADATA_NAME).exists())
        assertFalse(verified)
    }
}
