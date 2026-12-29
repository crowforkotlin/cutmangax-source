package com.crow.mangax.tools.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

class ComicDownloadStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun inspectReusesManifestAndPicksFirstRepairablePage() =
        runBlocking {
            val root = temp.newFolder("root")
            val chapter = chapterDir(root)
            writeManifest(
                chapter,
                listOf(
                    "1.jpg" to "http://example.com/1.jpg",
                    "2.jpg" to "https://user:pass@example.com/2.jpg",
                    "3.jpg" to "https://example.com/3.jpg",
                    "4.jpg" to "https://example.com/4.jpg",
                ),
            )
            val files = (1..4).map { page(chapter, "$it.jpg") }

            val audit = ComicDownloadStore.inspect(root) { false }

            assertEquals(4, audit.pages)
            assertEquals(4, audit.damaged)
            assertEquals(0, audit.invalidManifests)
            assertEquals(3, audit.repairable?.page)
            assertEquals("3.jpg", audit.repairable?.file?.name)
            assertEquals("书 · 第一话", audit.repairable?.chapter)
            assertEquals("https://example.com/3.jpg", ComicDownloadStore.repairSource(root, files[2]))

            writeManifest(chapter, listOf("3.jpg" to "https://example.com/new.jpg"))
            assertEquals("https://example.com/new.jpg", ComicDownloadStore.repairSource(root, files[2]))
        }

    @Test
    fun inspectUsesVerifiedManifestEvenIfFileChangesDuringRead() =
        runBlocking {
            val root = temp.newFolder("root")
            val chapter = chapterDir(root)
            writeManifest(
                chapter,
                listOf(
                    "1.jpg" to "http://example.com/1.jpg",
                    "2.jpg" to "https://example.com/2.jpg",
                ),
            )
            page(chapter, "1.jpg")
            page(chapter, "2.jpg")
            val manifest = File(chapter, "pages.json")
            val audit =
                ComicDownloadStore.inspect(root) {
                    manifest.writeText("""{"total":0,"pages":[]}""", Charsets.UTF_8)
                    false
                }

            assertEquals(2, audit.pages)
            assertEquals(2, audit.damaged)
            assertEquals(2, audit.repairable?.page)
        }

    @Test
    fun inspectTreatsReadableIOExceptionAsDamagedAndContinues() =
        runBlocking {
            val root = temp.newFolder("root")
            val chapter = chapterDir(root)
            writeManifest(
                chapter,
                listOf(
                    "1.jpg" to "https://example.com/1.jpg",
                    "2.jpg" to "https://example.com/2.jpg",
                ),
            )
            val first = page(chapter, "1.jpg")
            page(chapter, "2.jpg")
            val seen = mutableListOf<String>()
            val audit =
                ComicDownloadStore.inspect(root) { file ->
                    seen += file.name
                    if (file == first) throw IOException("坏图")
                    true
                }

            assertEquals(listOf("1.jpg", "2.jpg"), seen)
            assertEquals(2, audit.pages)
            assertEquals(1, audit.damaged)
            assertEquals(0, audit.invalidManifests)
            assertEquals(1, audit.repairable?.page)
            assertEquals("https://example.com/1.jpg", ComicDownloadStore.repairSource(root, first))
        }

    @Test
    fun inspectPropagatesCancellationFromReadable() =
        runBlocking {
            val root = temp.newFolder("root")
            val chapter = chapterDir(root)
            writeManifest(chapter, listOf("1.jpg" to "https://example.com/1.jpg"))
            page(chapter, "1.jpg")
            var cancelled = false
            try {
                ComicDownloadStore.inspect(root) { throw CancellationException("取消") }
            } catch (e: CancellationException) {
                cancelled = true
            }

            assertTrue(cancelled)
        }

    @Test
    fun inspectRejectsPathTraversalAndDuplicateNames() =
        runBlocking {
            val root = temp.newFolder("root")
            val traversal = chapterDir(root, chapter = "traversal")
            writeManifest(traversal, listOf("../evil.jpg" to "https://example.com/evil.jpg"))
            val duplicate = chapterDir(root, chapter = "duplicate")
            writeManifest(
                duplicate,
                listOf(
                    "1.jpg" to "https://example.com/1.jpg",
                    "1.jpg" to "https://example.com/2.jpg",
                ),
            )

            val audit = ComicDownloadStore.inspect(root) { true }

            assertEquals(0, audit.pages)
            assertEquals(0, audit.damaged)
            assertEquals(2, audit.invalidManifests)
            assertNull(audit.repairable)
            assertNull(ComicDownloadStore.repairSource(root, File(traversal, "../evil.jpg")))
        }

    @Test
    fun inspectRejectsDirectoryAndSymlinkPages() =
        runBlocking {
            val root = temp.newFolder("root")
            val chapter = chapterDir(root)
            writeManifest(
                chapter,
                listOf(
                    "dir.jpg" to "https://example.com/dir.jpg",
                    "link.jpg" to "https://example.com/link.jpg",
                ),
            )
            val dirPage = File(chapter, "dir.jpg").apply { mkdirs() }
            val outside = File(root, "outside.jpg").apply { writeBytes(byteArrayOf(1)) }
            val linkPage = File(chapter, "link.jpg")
            try {
                Files.createSymbolicLink(linkPage.toPath(), outside.toPath())
            } catch (e: Exception) {
                assumeNoException(e)
            }

            val audit = ComicDownloadStore.inspect(root) { true }

            assertEquals(2, audit.pages)
            assertEquals(2, audit.damaged)
            assertNull(audit.repairable)
            assertNull(ComicDownloadStore.repairSource(root, dirPage))
            assertNull(ComicDownloadStore.repairSource(root, linkPage))
        }

    private fun chapterDir(
        root: File,
        book: String = "book",
        chapter: String = "chapter",
    ): File = File(File(root, book), chapter).apply { mkdirs() }

    private fun writeManifest(
        chapter: File,
        pages: List<Pair<String, String>>,
        bookName: String = "书",
        chapterName: String = "第一话",
    ) {
        val rows = pages.joinToString(",") { (name, url) -> """{"file":"$name","url":"$url"}""" }
        val json = """{"book_name":"$bookName","chapter_name":"$chapterName","total":${pages.size},"pages":[$rows]}"""
        File(chapter, "pages.json").writeText(json, Charsets.UTF_8)
    }

    private fun page(
        chapter: File,
        name: String,
    ): File = File(chapter, name).apply { writeBytes(byteArrayOf(1)) }
}
