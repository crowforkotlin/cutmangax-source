package com.crow.mangax.tools.download

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DownloadedBooksFilterTest {
    @Test
    fun comicMatchesOnlyCompleteCandidates() {
        withTempRoot { root ->
            writeComicChapter(root, "book-complete", "chapter-a", listOf("001.jpg", "002.jpg"))
            writeComicChapter(root, "book-other", "chapter-a", listOf("001.jpg"))
            writeComicChapter(
                root,
                "book-missing-page",
                "chapter-a",
                listOf("001.jpg", "002.jpg"),
                createdPages = setOf("001.jpg"),
            )
            writeComicChapter(
                root,
                "book-empty-page",
                "chapter-a",
                listOf("001.jpg"),
                createdPages = emptySet(),
            )
            root.put("book-empty-page/chapter-a/001.jpg", "")
            writeComicChapter(
                root,
                "book-bad-total",
                "chapter-a",
                listOf("001.jpg", "002.jpg"),
                manifestTotal = 1,
            )
            writeComicChapter(
                root,
                "book-broken-chapter",
                "chapter-a",
                listOf("001.jpg"),
                createdPages = emptySet(),
            )
            writeComicChapter(root, "book-broken-chapter", "chapter-b", listOf("001.jpg"))
            root.put("book-corrupt-manifest/chapter-a/pages.json", "{not-json")
            val candidates =
                setOf(
                    "book-complete",
                    "book-missing-page",
                    "book-empty-page",
                    "book-bad-total",
                    "book-broken-chapter",
                    "book-corrupt-manifest",
                    "book-absent",
                )
            val found =
                runBlocking {
                    ComicDownloadStore.downloadedBookKeys(root, candidates)
                }
            assertEquals(setOf("book-complete", "book-broken-chapter"), found)
            val onlyMissing =
                runBlocking {
                    ComicDownloadStore.downloadedBookKeys(root, setOf("book-missing-page"))
                }
            assertTrue(onlyMissing.isEmpty())
        }
    }

    @Test
    fun comicRejectsInvalidKeys() {
        withTempRoot { root ->
            writeComicChapter(root, "book-ok", "chapter-a", listOf("001.jpg"))
            val candidates =
                setOf(
                    "",
                    "   ",
                    ".",
                    "..",
                    "../book-ok",
                    "book-ok/../book-ok",
                    "/book-ok",
                    "book\\ok",
                    "book\u0000ok",
                    "book-ok",
                )
            val found =
                runBlocking {
                    ComicDownloadStore.downloadedBookKeys(root, candidates)
                }
            assertEquals(setOf("book-ok"), found)
        }
    }

    @Test
    fun novelMatchesOnlyActivelyDownloadedCompleteVolumes() {
        withTempRoot { root ->
            writeNovelVolume(root, "novel-ok", "v1", downloaded = true)
            writeNovelVolume(root, "novel-reading-only", "v1", readOnly = true)
            writeNovelVolume(root, "novel-mixed", "v1", readOnly = true)
            writeNovelVolume(root, "novel-mixed", "v2", downloaded = true)
            writeNovelVolume(root, "novel-no-meta", "v1", meta = null, downloaded = true)
            writeNovelVolume(root, "novel-empty-text", "v1", text = "", downloaded = true)
            writeNovelVolume(root, "novel-no-text", "v1", text = null, downloaded = true)
            writeNovelVolume(root, "novel-other", "v1", downloaded = true)
            val before = snapshot(root)
            val candidates =
                setOf(
                    "novel-ok",
                    "novel-reading-only",
                    "novel-mixed",
                    "novel-no-meta",
                    "novel-empty-text",
                    "novel-no-text",
                    "novel-absent",
                )
            val found =
                runBlocking {
                    NovelDownloadStore.downloadedBookKeys(root, candidates)
                }
            assertEquals(setOf("novel-ok", "novel-mixed"), found)
            assertEquals(before, snapshot(root))
            val onlyReadCache =
                runBlocking {
                    NovelDownloadStore.downloadedBookKeys(root, setOf("novel-reading-only"))
                }
            assertTrue(onlyReadCache.isEmpty())
        }
    }

    @Test
    fun novelRejectsInvalidKeys() {
        withTempRoot { root ->
            writeNovelVolume(root, "novel-ok", "v1", downloaded = true)
            val candidates =
                setOf(
                    "",
                    "   ",
                    ".",
                    "..",
                    "../novel-ok",
                    "novel-ok/../novel-ok",
                    "/novel-ok",
                    "novel\\ok",
                    "novel\u0000ok",
                    "novel-ok",
                )
            val found =
                runBlocking {
                    NovelDownloadStore.downloadedBookKeys(root, candidates)
                }
            assertEquals(setOf("novel-ok"), found)
        }
    }

    @Test
    fun novelPendingTransactionIsNotCountedOrMutated() {
        withTempRoot { root ->
            writeNovelVolume(root, "novel-pending", "v1", downloaded = true)
            root.put("novel-pending/v1/volume.transaction", "new-pair-v1")
            val before = snapshot(root)
            val found =
                runBlocking {
                    NovelDownloadStore.downloadedBookKeys(root, setOf("novel-pending"))
                }
            assertTrue(found.isEmpty())
            assertEquals(before, snapshot(root))
        }
    }

    @Test
    fun emptyCandidatesDoNotAccessDisk() {
        val base = Files.createTempDirectory("downloaded-books-filter-empty").toFile()
        try {
            val missingComicStore = File(base, "missing-comic-store")
            val missingNovelStore = File(base, "missing-novel-store")
            val comic =
                runBlocking {
                    ComicDownloadStore.downloadedBookKeys(missingComicStore, emptySet())
                }
            val novel =
                runBlocking {
                    NovelDownloadStore.downloadedBookKeys(missingNovelStore, emptySet())
                }
            assertTrue(comic.isEmpty())
            assertTrue(novel.isEmpty())
            assertFalse(missingComicStore.exists())
            assertFalse(missingNovelStore.exists())
        } finally {
            base.deleteRecursively()
        }
    }

    private fun withTempRoot(block: (File) -> Unit) {
        val root = Files.createTempDirectory("downloaded-books-filter").toFile()
        try {
            block(root)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun File.put(
        relativePath: String,
        content: String,
    ): File {
        val target = File(this, relativePath)
        target.parentFile?.mkdirs()
        target.writeText(content, Charsets.UTF_8)
        return target
    }

    private fun writeComicChapter(
        root: File,
        bookUuid: String,
        chapterUuid: String,
        pageNames: List<String>,
        createdPages: Set<String> = pageNames.toSet(),
        manifestTotal: Int = pageNames.size,
    ) {
        val dir = "$bookUuid/$chapterUuid"
        root.put("$dir/pages.json", comicManifest(pageNames, manifestTotal))
        for (page in createdPages) {
            root.put("$dir/$page", "page-$page")
        }
    }

    private fun comicManifest(
        pageNames: List<String>,
        total: Int,
    ): String {
        val pages =
            pageNames.joinToString(separator = ",") { name ->
                """{"file":"$name","url":"https://example.invalid/$name"}"""
            }
        return """{"total":$total,"book_name":"测试漫画","chapter_name":"第1话","pages":[$pages]}"""
    }

    private fun writeNovelVolume(
        root: File,
        pathword: String,
        volumeId: String,
        text: String? = "卷正文",
        meta: String? = NOVEL_META,
        downloaded: Boolean = false,
        readOnly: Boolean = false,
    ) {
        val dir = "$pathword/$volumeId"
        if (text != null) root.put("$dir/volume.txt", text)
        if (meta != null) root.put("$dir/volume.json", meta)
        if (downloaded) root.put("$dir/downloaded.marker", "1")
        if (readOnly) root.put("$dir/reading-cache.marker", "1")
    }

    private fun snapshot(root: File): Map<String, String> =
        root
            .walkTopDown()
            .filter { it.isFile }
            .associate { file ->
                file.relativeTo(root).invariantSeparatorsPath to
                    "${file.lastModified()}:${file.readText(Charsets.UTF_8)}"
            }.toSortedMap()

    private companion object {
        const val NOVEL_META = """{"name":"第一卷","contents":[{"title":"第一话"}]}"""
    }
}
