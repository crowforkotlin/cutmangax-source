package com.crow.mangax.tools.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

class SummaryReadTest {
    @Test
    fun missingAndInvalidManifestDifferFromReadFailure() {
        val dir = Files.createTempDirectory("summary-test").toFile()
        try {
            val manifest = dir.resolve("pages.json")
            assertNull(readSummaryManifest(manifest))
            manifest.writeText("{")
            assertNull(readSummaryManifest(manifest))
            manifest.writeText("""{"pages":[]}""")
            assertEquals("""{"pages":[]}""", readSummaryText(manifest))
            assertTrue(runCatching { readSummaryManifest(dir) }.exceptionOrNull() is IOException)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun comicSummaryStrictThrowsOnUnreadableManifestWhileTolerantSkipsBrokenChapter() {
        val root = Files.createTempDirectory("summary-test").toFile()
        try {
            val book = root.resolve("book").apply { mkdirs() }
            val chapter = book.resolve("chapter").apply { mkdirs() }
            chapter.resolve("1.jpg").writeText("page")
            chapter.resolve("pages.json").writeText(
                """{"book_name":"作品","path_word":"book-path","total":1,"pages":[{"file":"1.jpg"}]}""",
            )
            book.resolve("broken").resolve("pages.json").mkdirs()
            assertTrue(runCatching { ComicDownloadStore.listBookSummaries(root, true) }.exceptionOrNull() is IOException)
            assertTrue(runCatching { ComicDownloadStore.readBookSummary(root, "book") }.exceptionOrNull() is IOException)
            val tolerant = ComicDownloadStore.listBookSummaries(root)
            assertEquals(1, tolerant.size)
            assertEquals("book", tolerant.single().bookUuid)
            assertEquals("作品", tolerant.single().name)
            assertEquals(1, tolerant.single().chapterCount)
            assertNull(ComicDownloadStore.readBookSummary(root, "missing"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun comicSummaryStrictThrowsOnUnreadableCoverWhileTolerantKeepsBook() {
        val root = Files.createTempDirectory("summary-test").toFile()
        try {
            val book = root.resolve("book").apply { mkdirs() }
            val chapter = book.resolve("chapter").apply { mkdirs() }
            chapter.resolve("1.jpg").writeText("page")
            chapter.resolve("pages.json").writeText(
                """{"book_name":"作品","path_word":"book-path","total":1,"pages":[{"file":"1.jpg"}]}""",
            )
            book.resolve("comic.json").mkdirs()
            assertTrue(runCatching { ComicDownloadStore.listBookSummaries(root, true) }.exceptionOrNull() is IOException)
            val tolerant = ComicDownloadStore.listBookSummaries(root)
            assertEquals(1, tolerant.size)
            assertNull(tolerant.single().cover)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun novelSummaryStrictThrowsOnUnreadableBookInfoWhileTolerantKeepsVolume() {
        val root = Files.createTempDirectory("summary-test").toFile()
        try {
            val book = root.resolve("novel").apply { mkdirs() }
            val volume = book.resolve("v1").apply { mkdirs() }
            volume.resolve("volume.txt").writeText("正文")
            volume.resolve("volume.json").writeText("""{"name":"第一卷","contents":[{},{}]}""")
            volume.resolve("downloaded.marker").writeText("1")
            book.resolve("book.json").mkdirs()
            assertTrue(runCatching { NovelDownloadStore.listBookSummaries(root, true) }.exceptionOrNull() is IOException)
            assertTrue(runCatching { NovelDownloadStore.readBookSummary(root, "novel") }.exceptionOrNull() is IOException)
            val tolerant = NovelDownloadStore.listBookSummaries(root)
            assertEquals(1, tolerant.size)
            assertEquals("novel", tolerant.single().mPathword)
            assertNull(tolerant.single().mBookName)
            assertEquals(1, tolerant.single().mVolumeCount)
            assertNull(NovelDownloadStore.readBookSummary(root, "missing"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun summaryListStrictThrowsWhenRootCannotBeListedWhileTolerantReturnsEmpty() {
        val root = Files.createTempDirectory("summary-test").toFile()
        try {
            val invalidRoot = root.resolve("not-directory").apply { writeText("x") }
            assertTrue(
                runCatching { ComicDownloadStore.listBookSummaries(invalidRoot, true) }
                    .exceptionOrNull() is IOException,
            )
            assertTrue(ComicDownloadStore.listBookSummaries(invalidRoot).isEmpty())
            assertTrue(
                runCatching { NovelDownloadStore.listBookSummaries(invalidRoot, true) }
                    .exceptionOrNull() is IOException,
            )
            assertTrue(NovelDownloadStore.listBookSummaries(invalidRoot).isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }
}
