package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class RestorePointStoreTest {
    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun saveAndReadRoundTripKeepsSingleFixedCopy() {
        val directory = File(tempFolder.root, "restore_point")
        val store = store(directory)
        val first = sampleSnapshot(exportedAtMillis = 1_000L, chapterUuid = "first")
        store.save(first)
        val firstRead = store.read()
        assertEquals(first, firstRead)
        assertEquals("first", firstRead?.chapters?.single()?.chapterCurrentUuid)
        assertEquals("Book", firstRead?.chapters?.single()?.bookName)
        assertEquals(1, firstRead?.comicPages?.size)
        assertEquals(1, firstRead?.novelPositions?.size)
        assertEquals(1, firstRead?.importedFonts?.size)
        assertEquals("bg.png", firstRead?.novelBackground?.fileName)
        assertTrue(store.exists())
        assertTrue((store.lastModifiedMillis() ?: 0L) > 0L)

        val second = sampleSnapshot(exportedAtMillis = 2_000L, chapterUuid = "second")
        store.save(second)
        val secondRead = store.read()
        assertEquals(second, secondRead)
        assertEquals("second", secondRead?.chapters?.single()?.chapterCurrentUuid)
        assertEquals(2_000L, secondRead?.exportedAtMillis)
        val files = directory.listFiles()?.filter { it.isFile }.orEmpty()
        assertEquals(listOf(RestorePointStore.FILE_NAME), files.map { it.name })
        assertFalse(File(directory, RestorePointStore.TEMP_FILE_NAME).exists())
    }

    @Test
    fun failedSaveKeepsOldCopyIntact() {
        val directory = File(tempFolder.root, "keep_old")
        val store = store(directory)
        val first = sampleSnapshot(exportedAtMillis = 1_000L, chapterUuid = "first")
        store.save(first)
        val target = File(directory, RestorePointStore.FILE_NAME)
        val oldBytes = target.readBytes()
        val blocker = File(directory, RestorePointStore.TEMP_FILE_NAME)
        assertTrue(blocker.mkdir())
        try {
            store.save(sampleSnapshot(exportedAtMillis = 2_000L, chapterUuid = "second"))
            fail("写入临时文件失败时必须抛出专用异常")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.IO, error.reason)
        }
        assertFalse(blocker.exists())
        assertTrue(target.readBytes().contentEquals(oldBytes))
        assertEquals(first, store.read())

        val limited = store(directory, maxBytes = 32L)
        try {
            limited.save(sampleSnapshot(exportedAtMillis = 3_000L, chapterUuid = "third"))
            fail("超过限额时必须抛出专用异常")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.TOO_LARGE, error.reason)
        }
        assertEquals(first, store.read())

        val second = sampleSnapshot(exportedAtMillis = 4_000L, chapterUuid = "second")
        store.save(second)
        assertEquals(second, store.read())
    }

    @Test
    fun failedAtomicReplaceKeepsOldCopyAndCleansTemp() {
        val directory = File(tempFolder.root, "replace_failed")
        val store = store(directory)
        val first = sampleSnapshot(exportedAtMillis = 1_000L, chapterUuid = "first")
        store.save(first)
        val target = File(directory, RestorePointStore.FILE_NAME)
        val oldBytes = target.readBytes()
        val failing = store(directory, moveFile = { _, _ -> false })
        try {
            failing.save(sampleSnapshot(exportedAtMillis = 2_000L, chapterUuid = "second"))
            fail("原子替换失败时必须抛出专用异常")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.IO, error.reason)
        }
        assertFalse(File(directory, RestorePointStore.TEMP_FILE_NAME).exists())
        assertTrue(target.readBytes().contentEquals(oldBytes))
        assertEquals(first, store.read())
    }

    @Test
    fun defaultMoveWritesFirstCopy() {
        val directory = File(tempFolder.root, "default_move")
        val store = RestorePointStore(directory)
        val snapshot = sampleSnapshot(exportedAtMillis = 7_000L, chapterUuid = "default")
        store.save(snapshot)
        assertEquals(snapshot, store.read())
    }

    @Test
    fun saveWritesUtf8AndReadReturnsActualContent() {
        val directory = File(tempFolder.root, "utf8_content")
        val store = store(directory)
        val snapshot =
            sampleSnapshot(exportedAtMillis = 6_000L, chapterUuid = "utf8").copy(
                chapters =
                    listOf(
                        ChapterProgressBackup(
                            bookUuid = "book-1",
                            bookName = "中文书名",
                            chapterType = 1,
                            chapterName = "第1章",
                            chapterCurrentUuid = "章节",
                            updatedAtMillis = 6_000L,
                        ),
                    ),
            )
        store.save(snapshot)
        val raw = File(directory, RestorePointStore.FILE_NAME).readText(Charsets.UTF_8)
        assertTrue(raw.contains("中文书名"))
        val readBack = store.read()
        assertEquals(snapshot, readBack)
        assertEquals("中文书名", readBack?.chapters?.single()?.bookName)
        assertEquals("第1章", readBack?.chapters?.single()?.chapterName)
    }

    @Test
    fun missingAndCorruptCopiesAreReportedSafely() {
        val directory = File(tempFolder.root, "missing_and_corrupt")
        val store = store(directory)
        assertNull(store.read())
        assertFalse(store.exists())
        assertNull(store.lastModifiedMillis())
        assertTrue(directory.mkdirs())
        val target = File(directory, RestorePointStore.FILE_NAME)
        target.writeText("{not-a-backup", Charsets.UTF_8)
        try {
            store.read()
            fail("损坏的副本必须抛出专用异常")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.INVALID, error.reason)
        }
        assertTrue(target.isFile)
        assertTrue(target.readText(Charsets.UTF_8).startsWith("{not-a-backup"))

        val wrongTarget = File(tempFolder.root, "target_is_directory")
        assertTrue(wrongTarget.mkdirs())
        assertTrue(File(wrongTarget, RestorePointStore.FILE_NAME).mkdirs())
        try {
            store(wrongTarget).read()
            fail("目标不是文件时必须抛出专用异常")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.INVALID, error.reason)
        }
    }

    @Test
    fun sizeLimitsRejectSaveAndReadWithoutDamagingOldCopy() {
        assertEquals(32L * 1024 * 1024, RestorePointStore.MAX_BYTES)
        val directory = File(tempFolder.root, "limits")
        val snapshot = sampleSnapshot(exportedAtMillis = 5_000L, chapterUuid = "limit")
        val tooSmallToSave = store(directory, maxBytes = 128L)
        try {
            tooSmallToSave.save(snapshot)
            fail("保存超过限额必须失败")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.TOO_LARGE, error.reason)
            assertTrue(error.cause is BackupTooLargeException)
        }
        assertFalse(File(directory, RestorePointStore.FILE_NAME).exists())

        val normal = store(directory)
        normal.save(snapshot)
        val tooSmallToRead = store(directory, maxBytes = 64L)
        try {
            tooSmallToRead.read()
            fail("读取超过限额必须失败")
        } catch (error: RestorePointException) {
            assertEquals(RestorePointException.Reason.TOO_LARGE, error.reason)
        }
        assertEquals(snapshot, normal.read())
    }

    private fun store(
        directory: File,
        maxBytes: Long = RestorePointStore.MAX_BYTES,
        moveFile: (File, File) -> Boolean = ::moveAtomically,
    ): RestorePointStore = RestorePointStore(directory, maxBytes, moveFile)

    /** 桌面 JVM 的 renameTo 不能覆盖已有文件，测试注入同目录原子移动；禁止先删目标或非原子复制。 */
    private fun moveAtomically(
        source: File,
        target: File,
    ): Boolean {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
        return true
    }

    private fun sampleSnapshot(
        exportedAtMillis: Long,
        chapterUuid: String,
    ): BackupSnapshot =
        BackupSnapshot(
            exportedAtMillis = exportedAtMillis,
            chapters =
                listOf(
                    ChapterProgressBackup(
                        bookUuid = "book-1",
                        bookName = "Book",
                        chapterType = 1,
                        chapterName = "Chapter",
                        chapterCurrentUuid = chapterUuid,
                        updatedAtMillis = exportedAtMillis,
                    ),
                ),
            comicPages =
                listOf(
                    ComicPageProgressBackup(
                        account = "local",
                        comicUuid = "comic-1",
                        chapterUuid = chapterUuid,
                        chapterId = 1,
                        chapterPagePosition = 2,
                        chapterPagePositionOffset = 3,
                        updatedAtMillis = exportedAtMillis,
                        createdAtMillis = exportedAtMillis,
                    ),
                ),
            novelPositions =
                listOf(
                    NovelPositionBackup(
                        account = "local",
                        pathword = "novel-1",
                        volumeId = "volume-1",
                        chapterIndex = 1,
                        index = 2,
                        offset = 3,
                        mode = 0,
                        updatedAtMillis = exportedAtMillis,
                    ),
                ),
            importedFonts =
                listOf(
                    ImportedFontBackup(
                        id = "font-1",
                        fileName = "font.ttf",
                        dataBase64 = "AA==",
                    ),
                ),
            novelBackground =
                NovelBackgroundBackup(
                    fileName = "bg.png",
                    dataBase64 = "AA==",
                ),
        )
}
