package com.crow.mangax.tools.download

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class DownloadResidualScannerTest {
    private lateinit var filesDir: File
    private val now = 1_700_000_000_000L
    private val day = 24L * 60L * 60L * 1000L

    @Before
    fun setUp() {
        filesDir = Files.createTempDirectory("download-preview").toFile()
    }

    @After
    fun tearDown() {
        filesDir.deleteRecursively()
    }

    private fun writeBytes(
        relative: String,
        size: Int,
        modified: Long = now - day - 1000L,
    ): File {
        val file = File(filesDir, relative)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(size) { 1 })
        file.setLastModified(modified)
        return file
    }

    private fun writeText(
        relative: String,
        text: String,
        modified: Long = now - day - 1000L,
    ): File {
        val file = File(filesDir, relative)
        file.parentFile?.mkdirs()
        file.writeText(text, Charsets.UTF_8)
        file.setLastModified(modified)
        return file
    }

    private fun writeManifest(
        chapter: String,
        pages: List<String>,
        total: Int = pages.size,
    ) {
        val rows = pages.joinToString(",") { """{"file":"$it"}""" }
        writeText("$chapter/pages.json", """{"total":$total,"pages":[$rows]}""")
    }

    private fun link(
        relative: String,
        target: File,
    ): Boolean {
        val link = File(filesDir, relative)
        link.parentFile?.mkdirs()
        return try {
            Files.createSymbolicLink(link.toPath(), target.toPath())
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun scan(): DownloadResidualScanner.Report = runBlocking { DownloadResidualScanner.scan(filesDir, now) }

    private fun snapshot(root: File): Map<String, Pair<Long, Long>> =
        root
            .walkTopDown()
            .filter { it != root }
            .associate { file -> file.relativeTo(root).path to (file.length() to file.lastModified()) }

    private fun assertThrowsIo(block: () -> Unit) {
        try {
            block()
            fail("应抛出 IO 异常")
        } catch (_: IOException) {
            // 预期失败向上传播，不能伪装成零残留。
        }
    }

    @Test
    fun missingRootsReturnEmptyReport() {
        assertEquals(DownloadResidualScanner.Report(), scan())
        File(filesDir, "downloads").mkdirs()
        assertEquals(DownloadResidualScanner.Report(), scan())
    }

    @Test
    fun timeBoundaryExcludesZeroFutureAndExactlyOneDay() {
        val chapter = "downloads/comic_download/book/chapter"
        writeManifest(chapter, listOf("0001.jpg"))
        writeBytes("$chapter/0001.jpg", 4)
        writeBytes("$chapter/pages.json.part", 1, now - day)
        writeBytes("$chapter/0002.png.part", 2, 0L)
        writeBytes("$chapter/0003.webp.part", 3, now + 1000L)
        writeBytes("$chapter/0004.jpg.part", 5, now - day - 1000L)
        writeBytes("$chapter/0005.png", 6, now - day)
        writeBytes("$chapter/0006.png", 7, now - day - 1000L)
        writeBytes("$chapter/0007.png", 8, now - 1000L)
        val report = scan()
        assertEquals(1, report.tempCount)
        assertEquals(5L, report.tempBytes)
        assertEquals(1, report.extraImageCount)
        assertEquals(7L, report.extraImageBytes)
    }

    @Test
    fun comicTempAndExtraImagesFilterNamesAndManifestReferences() {
        val chapter = "downloads/comic_download/book/chapter"
        writeManifest(chapter, listOf("0001.jpg", "0002.png"))
        writeBytes("$chapter/0001.jpg", 20)
        writeBytes("$chapter/0002.png", 20)
        writeBytes("$chapter/0003.webp", 11)
        writeBytes("$chapter/0004.JPG", 13)
        writeBytes("$chapter/cover.jpg", 9)
        writeBytes("$chapter/0003.webp.bak", 9)
        writeBytes("$chapter/123.png.part", 4)
        writeBytes("$chapter/1234.jpg.part", 5)
        writeBytes("$chapter/12345.jpeg.part", 6)
        writeBytes("$chapter/1234.verylong.part", 7)
        writeBytes("$chapter/1234.jpg.part.bak", 8)
        writeBytes("$chapter/pages.json.part", 3)
        val report = scan()
        assertEquals(3, report.tempCount)
        assertEquals(14L, report.tempBytes)
        assertEquals(2, report.extraImageCount)
        assertEquals(24L, report.extraImageBytes)
    }

    @Test
    fun missingCorruptOrInvalidManifestDoesNotCountExtraImages() {
        writeBytes("downloads/comic_download/book/missing/0001.png", 10)
        writeText("downloads/comic_download/book/corrupt/pages.json", "{")
        writeBytes("downloads/comic_download/book/corrupt/0001.png", 11)
        writeManifest("downloads/comic_download/book/mismatch", listOf("0001.jpg"), total = 2)
        writeBytes("downloads/comic_download/book/mismatch/0001.jpg", 12)
        writeBytes("downloads/comic_download/book/mismatch/0002.jpg", 13)
        writeManifest("downloads/comic_download/book/empty", emptyList(), total = 0)
        writeBytes("downloads/comic_download/book/empty/0001.jpg", 14)
        val report = scan()
        assertEquals(0, report.extraImageCount)
        assertEquals(0L, report.extraImageBytes)
        assertEquals(0, report.tempCount)
    }

    @Test
    fun novelTempsSkipTransactionalVolumesAndIgnoreBackups() {
        val book = "downloads/novel_download/book"
        writeBytes("$book/book.json.tmp", 10)
        writeBytes("$book/info.json.tmp", 20)
        writeBytes("$book/book.json.tmp.bak", 30)
        writeBytes("$book/info.json.bak", 30)
        writeBytes("$book/volume.txt.tmp", 30)
        writeBytes("$book/v1/volume.txt.tmp", 30)
        writeBytes("$book/v1/volume.json.tmp", 40)
        writeBytes("$book/v1/nested/volume.txt.tmp", 50)
        writeText("$book/v2/volume.transaction", "tx")
        writeBytes("$book/v2/volume.txt.tmp", 100)
        writeBytes("$book/v2/volume.json.tmp", 200)
        writeText("$book/v3/volume.transaction.tmp", "tx")
        writeBytes("$book/v3/volume.txt.tmp", 100)
        writeBytes("$book/v4/volume.txt.tmp.bak", 100)
        writeBytes("$book/v4/volume.json.tmp.old", 100)
        writeBytes("$book/v4/volume.bak", 100)
        writeBytes("downloads/other/book/chapter/book.json.tmp", 100)
        val report = scan()
        assertEquals(4, report.tempCount)
        assertEquals(100L, report.tempBytes)
        assertEquals(0, report.extraImageCount)
        assertEquals(0L, report.extraImageBytes)
    }

    @Test
    fun reportsCountsAndBytesWithoutWriting() {
        val chapter = "downloads/comic_download/book/chapter"
        writeManifest(chapter, listOf("0001.jpg"))
        writeBytes("$chapter/0001.jpg", 20)
        writeBytes("$chapter/pages.json.part", 100)
        writeBytes("$chapter/0001.jpg.part", 50)
        writeBytes("$chapter/0002.png", 30)
        writeBytes("$chapter/0003.png", 40, now - 1000L)
        val novel = "downloads/novel_download/book"
        writeBytes("$novel/book.json.tmp", 60)
        writeBytes("$novel/info.json.tmp", 70)
        writeBytes("$novel/v/volume.txt.tmp", 80)
        writeBytes("$novel/v/volume.json.tmp", 90)
        val before = snapshot(filesDir)
        val report = scan()
        assertEquals(DownloadResidualScanner.Report(6, 450L, 1, 30L), report)
        assertEquals(before, snapshot(filesDir))
    }

    @Test
    fun ioFailureThrowsInsteadOfReportingSuccess() {
        writeText("downloads", "not a directory")
        assertThrowsIo { scan() }
        File(filesDir, "downloads").delete()
        File(filesDir, "downloads").mkdirs()
        writeText("downloads/comic_download", "not a directory")
        assertThrowsIo { scan() }
    }

    @Test
    fun symlinkedDownloadsRootIsExcluded() {
        writeBytes("outside/comic_download/book/chapter/pages.json.part", 10)
        val created = link("downloads", File(filesDir, "outside"))
        assumeTrue("当前文件系统不支持符号链接", created)
        assertEquals(DownloadResidualScanner.Report(), scan())
    }

    @Test
    fun symlinkedChildrenAndManifestsAreExcluded() {
        val chapter = "downloads/comic_download/book/chapter"
        writeManifest(chapter, listOf("0001.jpg"))
        writeBytes("$chapter/0001.jpg", 20)
        writeBytes("$chapter/pages.json.part", 4)
        writeBytes("$chapter/0002.png", 6)
        writeBytes("outside/book/chapter/pages.json.part", 100)
        writeBytes("outside/book/chapter/0003.png", 100)
        writeBytes("outside/0004.png", 100)
        writeBytes("outside/book.json.tmp", 100)
        writeBytes("outside/volume.txt.tmp", 100)
        val bookLink = link("downloads/comic_download/linkbook", File(filesDir, "outside/book"))
        val chapterLink = link("$chapter/linkchapter", File(filesDir, "outside/book/chapter"))
        val fileLink = link("$chapter/0004.png", File(filesDir, "outside/0004.png"))
        val manifestLink =
            link("downloads/comic_download/book/linkmanifest/pages.json", File(filesDir, "$chapter/pages.json"))
        writeBytes("downloads/comic_download/book/linkmanifest/0005.png", 50)
        val novel = "downloads/novel_download/book"
        writeBytes("$novel/book.json.tmp", 2)
        writeBytes("$novel/v/volume.txt.tmp", 3)
        val novelBookLink = link("downloads/novel_download/linkbook", File(filesDir, "outside/book"))
        val novelVolumeLink = link("$novel/linkvolume", File(filesDir, "outside/book/chapter"))
        val bookTempLink = link("$novel/info.json.tmp", File(filesDir, "outside/book.json.tmp"))
        val volumeTempLink = link("$novel/v/volume.json.tmp", File(filesDir, "outside/volume.txt.tmp"))
        assumeTrue(
            "当前文件系统不支持符号链接",
            bookLink && chapterLink && fileLink && manifestLink &&
                novelBookLink && novelVolumeLink && bookTempLink && volumeTempLink,
        )
        val report = scan()
        assertEquals(3, report.tempCount)
        assertEquals(9L, report.tempBytes)
        assertEquals(1, report.extraImageCount)
        assertEquals(6L, report.extraImageBytes)
    }

    @Test
    fun tempNamedDirectoriesFollowOriginalScope() {
        val chapter = "downloads/comic_download/book/chapter"
        writeManifest(chapter, listOf("0001.jpg"))
        writeBytes("$chapter/0001.jpg", 20)
        // 漫画章节下与临时文件同名的目录不是文件，不计入残留。
        File(filesDir, "$chapter/0001.jpg.part").mkdirs()
        writeBytes("$chapter/0001.jpg.part/0002.jpg.part", 30)
        // 小说书目录下与临时文件同名的目录仍按卷目录扫描。
        val novel = "downloads/novel_download/book"
        writeBytes("$novel/book.json.tmp/volume.txt.tmp", 12)
        val report = scan()
        assertEquals(1, report.tempCount)
        assertEquals(12L, report.tempBytes)
        assertEquals(0, report.extraImageCount)
        assertEquals(0L, report.extraImageBytes)
    }

    @Test
    fun manifestPageNamesRejectsInvalidManifests() {
        val root = File(filesDir, "manifest")
        writeText("manifest/valid/pages.json", """{"total":2,"pages":[{"file":"0001.jpg"},{"file":"0002.png"}]}""")
        assertEquals(setOf("0001.jpg", "0002.png"), ComicDownloadStore.manifestPageNames(File(root, "valid")))
        writeText("manifest/duplicate/pages.json", """{"total":2,"pages":[{"file":"0001.jpg"},{"file":"0001.jpg"}]}""")
        assertNull(ComicDownloadStore.manifestPageNames(File(root, "duplicate")))
        writeText("manifest/escape/pages.json", """{"total":1,"pages":[{"file":"../0001.jpg"}]}""")
        assertNull(ComicDownloadStore.manifestPageNames(File(root, "escape")))
        writeText("manifest/part/pages.json", """{"total":1,"pages":[{"file":"0001.jpg.part"}]}""")
        assertNull(ComicDownloadStore.manifestPageNames(File(root, "part")))
        writeText("manifest/empty/pages.json", "")
        assertNull(ComicDownloadStore.manifestPageNames(File(root, "empty")))
    }
}
