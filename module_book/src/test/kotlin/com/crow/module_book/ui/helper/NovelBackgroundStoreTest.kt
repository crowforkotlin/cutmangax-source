package com.crow.module_book.ui.helper

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

class NovelBackgroundStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun newDir(): File = temporaryFolder.newFolder("novel_bg")

    private fun uuid(index: Int): String {
        val suffix = index.toString().padStart(12, '0')
        return "00000000-0000-0000-0000-$suffix"
    }

    private fun writeImage(
        dir: File,
        name: String,
        content: String = "good",
        modified: Long? = null,
    ): File {
        val file = File(dir, name)
        file.writeText(content)
        if (modified != null) {
            assertTrue(file.setLastModified(modified))
        }
        return file
    }

    private fun childNames(dir: File): List<String> = dir.listFiles().orEmpty().map { file -> file.name }

    @Test
    fun recentReturnsActiveFirstThenModifiedDescendingAndCapsAtSix() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val files =
            (1..8).map { index ->
                writeImage(dir, uuid(index), modified = base + index * 60_000L)
            }
        val active = files[1]
        val before = files.associate { file -> file.name to file.lastModified() }
        val result = NovelBackgroundStore.recentFiles(dir, active.absolutePath) { true }
        val expected =
            listOf(
                active.absolutePath,
                files[7].absolutePath,
                files[6].absolutePath,
                files[5].absolutePath,
                files[4].absolutePath,
                files[3].absolutePath,
            )
        assertEquals(expected, result)
        assertEquals(6, result.size)
        files.forEach { file ->
            assertTrue(file.exists())
            assertEquals(before.getValue(file.name), file.lastModified())
        }
    }

    @Test
    fun recentIncludesLegacyImageAndSortsWithoutValidActive() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val older = writeImage(dir, uuid(1), modified = base)
        val legacy = writeImage(dir, "background.img", modified = base + 60_000L)
        val externalDir = temporaryFolder.newFolder("external")
        val external = writeImage(externalDir, uuid(2), modified = base + 120_000L)
        val result = NovelBackgroundStore.recentFiles(dir, external.absolutePath) { true }
        assertEquals(listOf(legacy.absolutePath, older.absolutePath), result)
    }

    @Test
    fun recentExcludesEmptyCorruptPartUnmanagedAndSymlinkFiles() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val valid = writeImage(dir, uuid(1), content = "good", modified = base + 120_000L)
        val legacy = writeImage(dir, "background.img", content = "good", modified = base + 60_000L)
        writeImage(dir, uuid(2), content = "", modified = base + 300_000L)
        writeImage(dir, uuid(3), content = "bad", modified = base + 300_000L)
        val part = writeImage(dir, "${uuid(4)}.part", content = "good", modified = base + 300_000L)
        val unmanaged = writeImage(dir, "other.png", content = "good", modified = base + 300_000L)
        val externalDir = temporaryFolder.newFolder("external")
        val externalTarget =
            writeImage(
                externalDir,
                uuid(5),
                content = "good",
                modified = base + 300_000L,
            )
        val link = File(dir, uuid(6))
        // 部分系统创建符号链接需要额外权限，创建失败时跳过符号链接断言，其余越界检查照常执行。
        val linkCreated =
            runCatching {
                Files.createSymbolicLink(link.toPath(), externalTarget.toPath())
            }.isSuccess
        val acceptGood: (File) -> Boolean = { file -> file.readText() == "good" }
        val result = NovelBackgroundStore.recentFiles(dir, link.absolutePath, acceptGood)
        assertEquals(listOf(valid.absolutePath, legacy.absolutePath), result)
        assertTrue(part.exists())
        assertTrue(unmanaged.exists())
        if (linkCreated) {
            assertFalse(result.contains(link.absolutePath))
            assertTrue(Files.isSymbolicLink(link.toPath()))
        }
    }

    @Test
    fun activateTouchesActiveProtectsItAndTrimsOldestBeyondSix() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val files =
            (1..8).map { index ->
                writeImage(dir, uuid(index), modified = base + index * 60_000L)
            }
        val active = files[0]
        val now = base + 100 * 60_000L
        val result = NovelBackgroundStore.activateFiles(dir, active.absolutePath, now) { true }
        val expected =
            listOf(
                active.absolutePath,
                files[7].absolutePath,
                files[6].absolutePath,
                files[5].absolutePath,
                files[4].absolutePath,
                files[3].absolutePath,
            )
        assertEquals(expected, result)
        assertEquals(now, active.lastModified())
        assertTrue(active.exists())
        assertFalse(files[1].exists())
        assertFalse(files[2].exists())
        files.filterIndexed { index, _ -> index != 1 && index != 2 }.forEach { file ->
            assertTrue(file.exists())
        }
    }

    @Test
    fun activateKeepsActiveEvenWhenTimestampIsOlderThanHistory() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val files =
            (1..8).map { index ->
                writeImage(dir, uuid(index), modified = base + index * 60_000L)
            }
        val active = files[0]
        val olderNow = base - 60_000L
        val result = NovelBackgroundStore.activateFiles(dir, active.absolutePath, olderNow) { true }
        assertEquals(active.absolutePath, result.first())
        assertEquals(6, result.size)
        assertTrue(active.exists())
        assertEquals(olderNow, active.lastModified())
        assertFalse(files[1].exists())
        assertFalse(files[2].exists())
    }

    @Test
    fun activateWithBlankPathOnlyTrimsHistoryAndDoesNotTouchFiles() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val files =
            (1..8).map { index ->
                writeImage(dir, uuid(index), modified = base + index * 60_000L)
            }
        val before = files.associate { file -> file.name to file.lastModified() }
        val result = NovelBackgroundStore.activateFiles(dir, "", base + 100 * 60_000L) { true }
        val expected =
            listOf(
                files[7].absolutePath,
                files[6].absolutePath,
                files[5].absolutePath,
                files[4].absolutePath,
                files[3].absolutePath,
                files[2].absolutePath,
            )
        assertEquals(expected, result)
        assertFalse(files[0].exists())
        assertFalse(files[1].exists())
        files.drop(2).forEach { file ->
            assertTrue(file.exists())
            assertEquals(before.getValue(file.name), file.lastModified())
        }
    }

    @Test
    fun activateIgnoresExternalPathAndOnlyTrimsManagedImages() {
        val dir = newDir()
        val base = 1_700_000_000_000L
        val files =
            (1..8).map { index ->
                writeImage(dir, uuid(index), modified = base + index * 60_000L)
            }
        val part =
            writeImage(
                dir,
                "${uuid(9)}.part",
                content = "good",
                modified = base - 60_000L,
            )
        val unmanaged =
            writeImage(
                dir,
                "other.png",
                content = "good",
                modified = base - 60_000L,
            )
        val externalDir = temporaryFolder.newFolder("external")
        val externalModified = base + 100 * 60_000L
        val external =
            writeImage(
                externalDir,
                uuid(10),
                content = "good",
                modified = externalModified,
            )
        val result =
            NovelBackgroundStore.activateFiles(
                dir,
                external.absolutePath,
                base + 200 * 60_000L,
            ) { true }
        assertEquals(files.drop(2).map { file -> file.absolutePath }.reversed(), result)
        assertFalse(result.contains(external.absolutePath))
        assertTrue(external.exists())
        assertEquals(externalModified, external.lastModified())
        assertTrue(part.exists())
        assertTrue(unmanaged.exists())
        assertFalse(files[0].exists())
        assertFalse(files[1].exists())
        files.drop(2).forEach { file -> assertTrue(file.exists()) }
    }

    @Test
    fun clearFileDeletesOnlyLegalDirectOwnedFiles() {
        val dir = newDir()
        val uuidFile = writeImage(dir, uuid(1))
        val legacyFile = writeImage(dir, "background.img")
        val unmanaged = writeImage(dir, "other.png")
        val part = writeImage(dir, "${uuid(2)}.part")
        val directoryNamedUuid = File(dir, uuid(3)).apply { assertTrue(mkdirs()) }
        val externalDir = temporaryFolder.newFolder("external")
        val external = writeImage(externalDir, uuid(4))
        assertTrue(NovelBackgroundStore.clearFile(dir, uuidFile.absolutePath))
        assertTrue(NovelBackgroundStore.clearFile(dir, legacyFile.absolutePath))
        assertFalse(uuidFile.exists())
        assertFalse(legacyFile.exists())
        assertFalse(NovelBackgroundStore.clearFile(dir, unmanaged.absolutePath))
        assertFalse(NovelBackgroundStore.clearFile(dir, part.absolutePath))
        assertFalse(NovelBackgroundStore.clearFile(dir, external.absolutePath))
        assertFalse(
            NovelBackgroundStore.clearFile(
                dir,
                File(dir, "../external/${external.name}").path,
            ),
        )
        assertFalse(NovelBackgroundStore.clearFile(dir, directoryNamedUuid.absolutePath))
        assertTrue(unmanaged.exists())
        assertTrue(part.exists())
        assertTrue(directoryNamedUuid.exists())
        assertTrue(external.exists())
        assertFalse(NovelBackgroundStore.clearFile(dir, ""))
        assertFalse(
            NovelBackgroundStore.clearFile(
                File(temporaryFolder.root, "missing"),
                uuidFile.absolutePath,
            ),
        )
        val link = File(dir, uuid(5))
        val linkTarget = writeImage(externalDir, uuid(6))
        val linkCreated =
            runCatching {
                Files.createSymbolicLink(link.toPath(), linkTarget.toPath())
            }.isSuccess
        if (linkCreated) {
            assertFalse(NovelBackgroundStore.clearFile(dir, link.absolutePath))
            assertTrue(Files.isSymbolicLink(link.toPath()))
            assertTrue(linkTarget.exists())
        }
        val linkedDir = File(temporaryFolder.root, "linked_novel_bg")
        val linkedDirCreated =
            runCatching {
                Files.createSymbolicLink(linkedDir.toPath(), externalDir.toPath())
            }.isSuccess
        if (linkedDirCreated) {
            assertFalse(NovelBackgroundStore.clearFile(linkedDir, external.absolutePath))
            assertTrue(external.exists())
        }
    }

    @Test
    fun readBytesFromReadsOwnedFilesAndEnforcesLimit() {
        val dir = newDir()
        val uuidFile = writeImage(dir, uuid(1), content = "1234")
        val legacyFile = writeImage(dir, "background.img", content = "ab")
        val uuidBytes = NovelBackgroundStore.readBytesFrom(dir, uuidFile.absolutePath, 4L)
        assertArrayEquals("1234".toByteArray(), uuidBytes ?: ByteArray(0))
        val legacyBytes = NovelBackgroundStore.readBytesFrom(dir, legacyFile.absolutePath, 100L)
        assertArrayEquals("ab".toByteArray(), legacyBytes ?: ByteArray(0))
        assertNull(NovelBackgroundStore.readBytesFrom(dir, uuidFile.absolutePath, 3L))
        assertNull(NovelBackgroundStore.readBytesFrom(dir, uuidFile.absolutePath, 0L))
        val empty = writeImage(dir, uuid(2), content = "")
        assertNull(NovelBackgroundStore.readBytesFrom(dir, empty.absolutePath, 100L))
        val unmanaged = writeImage(dir, "other.png", content = "x")
        assertNull(NovelBackgroundStore.readBytesFrom(dir, unmanaged.absolutePath, 100L))
        val part = writeImage(dir, "${uuid(3)}.part", content = "x")
        assertNull(NovelBackgroundStore.readBytesFrom(dir, part.absolutePath, 100L))
        val externalDir = temporaryFolder.newFolder("external")
        val external = writeImage(externalDir, uuid(4), content = "x")
        assertNull(NovelBackgroundStore.readBytesFrom(dir, external.absolutePath, 100L))
        assertNull(
            NovelBackgroundStore.readBytesFrom(
                dir,
                File(dir, "../external/${external.name}").path,
                100L,
            ),
        )
        assertNull(NovelBackgroundStore.readBytesFrom(dir, null, 100L))
        val atLimit =
            File(dir, uuid(5)).apply {
                writeBytes(ByteArray(NovelBackgroundStore.MAX_IMAGE_BYTES.toInt()))
            }
        val atLimitBytes =
            NovelBackgroundStore.readBytesFrom(
                dir,
                atLimit.absolutePath,
                Long.MAX_VALUE,
            )
        assertNotNull(atLimitBytes)
        assertEquals(
            NovelBackgroundStore.MAX_IMAGE_BYTES.toInt(),
            atLimitBytes?.size ?: -1,
        )
        val overLimit =
            File(dir, uuid(6)).apply {
                writeBytes(ByteArray((NovelBackgroundStore.MAX_IMAGE_BYTES + 1L).toInt()))
            }
        assertNull(
            NovelBackgroundStore.readBytesFrom(
                dir,
                overLimit.absolutePath,
                Long.MAX_VALUE,
            ),
        )
        val link = File(dir, uuid(7))
        val linkTarget = writeImage(externalDir, uuid(8), content = "x")
        val linkCreated =
            runCatching {
                Files.createSymbolicLink(link.toPath(), linkTarget.toPath())
            }.isSuccess
        if (linkCreated) {
            assertNull(NovelBackgroundStore.readBytesFrom(dir, link.absolutePath, 100L))
        }
    }

    @Test
    fun importStreamPublishesAndCleansTempOnFailureWithoutTouchingOld() {
        val dir = newDir()
        val old = writeImage(dir, "background.img", content = "old")
        val acceptNew: (File) -> Boolean = { file -> file.readText() == "new-image" }
        val created =
            NovelBackgroundStore.importStreamToDir(
                dir,
                ByteArrayInputStream("new-image".toByteArray()),
                acceptNew,
            )
        assertNotNull(created)
        val createdFile = File(created!!)
        assertTrue(createdFile.exists())
        assertEquals("new-image", createdFile.readText())
        assertEquals(dir.canonicalFile, createdFile.parentFile?.canonicalFile)
        assertTrue(old.exists())
        assertEquals("old", old.readText())
        assertFalse(childNames(dir).any { name -> name.endsWith(".part") })
        assertNull(
            NovelBackgroundStore.importStreamToDir(
                dir,
                ByteArrayInputStream("broken".toByteArray()),
            ) { false },
        )
        assertTrue(old.exists())
        assertEquals("old", old.readText())
        assertEquals(2, childNames(dir).size)
        val failing =
            object : InputStream() {
                private var readCount = 0

                override fun read(): Int {
                    readCount += 1
                    if (readCount <= 4) return 120
                    throw IOException("模拟读取失败")
                }
            }
        assertNull(NovelBackgroundStore.importStreamToDir(dir, failing) { true })
        assertTrue(old.exists())
        assertEquals("old", old.readText())
        assertFalse(childNames(dir).any { name -> name.endsWith(".part") })
        assertEquals(2, childNames(dir).size)
        val overLimit =
            object : InputStream() {
                private var remaining = NovelBackgroundStore.MAX_IMAGE_BYTES + 1L

                override fun read(): Int {
                    if (remaining <= 0L) return -1
                    remaining -= 1L
                    return 1
                }

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int {
                    if (remaining <= 0L) return -1
                    val count = minOf(len.toLong(), remaining).toInt()
                    remaining -= count.toLong()
                    return count
                }
            }
        assertNull(NovelBackgroundStore.importStreamToDir(dir, overLimit) { true })
        assertTrue(old.exists())
        assertFalse(childNames(dir).any { name -> name.endsWith(".part") })
        assertEquals(2, childNames(dir).size)
    }

    @Test
    fun importBytesPublishesAndEnforcesLimitAndValidation() {
        val dir = newDir()
        val old = writeImage(dir, uuid(1), content = "old")
        val acceptPayload: (File) -> Boolean = { file -> file.readText() == "payload" }
        val created =
            NovelBackgroundStore.importBytesToDir(
                dir,
                "payload".toByteArray(),
                acceptPayload,
            )
        assertNotNull(created)
        val createdFile = File(created!!)
        assertEquals("payload", createdFile.readText())
        assertTrue(old.exists())
        val overLimit = ByteArray((NovelBackgroundStore.MAX_IMAGE_BYTES + 1L).toInt())
        assertNull(NovelBackgroundStore.importBytesToDir(dir, overLimit) { true })
        assertNull(NovelBackgroundStore.importBytesToDir(dir, ByteArray(0)) { true })
        assertNull(
            NovelBackgroundStore.importBytesToDir(dir, "bad".toByteArray()) { false },
        )
        assertTrue(old.exists())
        assertEquals("old", old.readText())
        val names = childNames(dir)
        assertEquals(2, names.size)
        assertFalse(names.any { name -> name.endsWith(".part") })
        assertTrue(names.contains(old.name))
        assertTrue(names.contains(createdFile.name))
    }

    @Test
    fun copyLimitedAllowsExactLimitAndRejectsExceedingBytes() {
        val max = NovelBackgroundStore.MAX_IMAGE_BYTES
        val exact = ByteArray(max.toInt()) { 1 }
        val exactOut = ByteArrayOutputStream()
        assertTrue(NovelBackgroundStore.copyLimited(ByteArrayInputStream(exact), exactOut, max))
        assertEquals(max.toInt(), exactOut.size())
        val overOut = ByteArrayOutputStream()
        val overInput = ByteArrayInputStream(ByteArray(max.toInt() + 1))
        assertFalse(NovelBackgroundStore.copyLimited(overInput, overOut, max))
        val smallOut = ByteArrayOutputStream()
        val smallInput = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        assertTrue(NovelBackgroundStore.copyLimited(smallInput, smallOut, 3L))
        assertArrayEquals(byteArrayOf(1, 2, 3), smallOut.toByteArray())
        val emptyOut = ByteArrayOutputStream()
        val emptyInput = ByteArrayInputStream(ByteArray(0))
        assertFalse(NovelBackgroundStore.copyLimited(emptyInput, emptyOut, max))
    }

    @Test
    fun isSupportedImageSizeRejectsInvalidAndOversizedDimensions() {
        assertTrue(NovelBackgroundStore.isSupportedImageSize(1080, 1920))
        assertTrue(NovelBackgroundStore.isSupportedImageSize(4096, 4096))
        assertTrue(NovelBackgroundStore.isSupportedImageSize(8192, 2048))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(0, 100))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(100, 0))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(-1, 100))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(8193, 1))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(1, 8193))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(5000, 5000))
        assertFalse(NovelBackgroundStore.isSupportedImageSize(8192, 4096))
    }

    @Test
    fun missingOrInvalidDirectoryReturnsEmptyAndValidatorFailureIsIgnored() {
        val missing = File(temporaryFolder.root, "missing")
        assertTrue(NovelBackgroundStore.recentFiles(missing, null) { true }.isEmpty())
        assertTrue(NovelBackgroundStore.activateFiles(missing, null, 0L) { true }.isEmpty())
        assertFalse(missing.exists())
        val notDirectory = File(temporaryFolder.root, "not_dir").apply { writeText("x") }
        assertTrue(NovelBackgroundStore.recentFiles(notDirectory, null) { true }.isEmpty())
        val dir = newDir()
        val base = 1_700_000_000_000L
        val first = writeImage(dir, uuid(1), modified = base + 60_000L)
        val second = writeImage(dir, uuid(2), modified = base)
        val acceptExceptSecond: (File) -> Boolean = { file ->
            if (file.name == second.name) throw IllegalStateException("模拟校验异常")
            true
        }
        val result = NovelBackgroundStore.recentFiles(dir, first.absolutePath, acceptExceptSecond)
        assertEquals(listOf(first.absolutePath), result)
        assertTrue(second.exists())
    }
}
