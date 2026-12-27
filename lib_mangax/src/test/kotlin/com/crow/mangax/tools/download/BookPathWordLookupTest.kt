package com.crow.mangax.tools.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BookPathWordLookupTest {
    @get:Rule val temp = TemporaryFolder()

    private fun chapter(
        book: File,
        name: String,
        pathWord: String? = null,
        complete: Boolean = true,
    ): File {
        val dir = book.resolve(name)
        dir.mkdirs()
        val field = if (pathWord == null) "" else ",\"path_word\":\"$pathWord\""
        dir.resolve("pages.json").writeText("""{"total":1,"pages":[{"file":"0000.jpg"}]$field}""")
        if (complete) dir.resolve("0000.jpg").writeText("image")
        return dir
    }

    private fun book(
        id: String,
        info: String? = null,
        pathWord: String? = null,
        complete: Boolean = true,
    ): File {
        val dir = temp.newFolder(id)
        if (info != null) dir.resolve("comic.json").writeText(info)
        chapter(dir, "chapter", pathWord, complete)
        return dir
    }

    @Test fun blankInputReturnsNull() {
        book("a", info = """{"comic":{"path_word":"pw"}}""", pathWord = "pw")
        assertNull(ComicDownloadStore.bookUuidByPathWord(temp.root, " "))
    }

    @Test fun readsNestedAndTopLevelPathWordFromInfo() {
        book("nested", info = """{"comic":{"path_word":"nested-pw"}}""")
        book("flat", info = """{"path_word":"flat-pw"}""")
        assertEquals("nested", ComicDownloadStore.bookUuidByPathWord(temp.root, "nested-pw"))
        assertEquals("flat", ComicDownloadStore.bookUuidByPathWord(temp.root, "flat-pw"))
    }

    @Test fun fallsBackToLegacyManifestWithoutUsableInfo() {
        book("legacy", pathWord = "legacy-pw")
        book("old-info", info = """{"name":"missing-path-word"}""", pathWord = "old-info-pw")
        assertEquals("legacy", ComicDownloadStore.bookUuidByPathWord(temp.root, "legacy-pw"))
        assertEquals("old-info", ComicDownloadStore.bookUuidByPathWord(temp.root, "old-info-pw"))
    }

    @Test fun corruptInfoFallsBackToLegacyManifest() {
        book("broken", info = "{broken", pathWord = "pw")
        assertEquals("broken", ComicDownloadStore.bookUuidByPathWord(temp.root, "pw"))
    }

    @Test fun corruptManifestDoesNotMatch() {
        val dir = temp.newFolder("broken")
        val chapterDir = dir.resolve("chapter")
        chapterDir.mkdirs()
        chapterDir.resolve("pages.json").writeText("{broken")
        chapterDir.resolve("0000.jpg").writeText("image")
        assertNull(ComicDownloadStore.bookUuidByPathWord(temp.root, "pw"))
    }

    @Test fun partialDownloadDoesNotMatch() {
        book("partial-info", info = """{"comic":{"path_word":"info-pw"}}""", pathWord = "info-pw", complete = false)
        book("partial-legacy", pathWord = "legacy-pw", complete = false)
        assertNull(ComicDownloadStore.bookUuidByPathWord(temp.root, "info-pw"))
        assertNull(ComicDownloadStore.bookUuidByPathWord(temp.root, "legacy-pw"))
    }

    @Test fun partialCandidateFallsThroughToCompleteBook() {
        book("a", info = """{"comic":{"path_word":"pw"}}""", complete = false)
        book("b", info = """{"comic":{"path_word":"pw"}}""")
        assertEquals("b", ComicDownloadStore.bookUuidByPathWord(temp.root, "pw"))
    }

    @Test fun deterministicSortedOrderAndEarlyStop() {
        val second = book("b", info = """{"comic":{"path_word":"pw"}}""")
        val first = book("a", info = """{"comic":{"path_word":"pw"}}""")
        val later = temp.newFolder("z")
        val guardedLater =
            object : File(later.path) {
                override fun listFiles(): Array<File>? = throw AssertionError("命中后不应继续扫描其他作品")
            }
        val root =
            object : File(temp.root.path) {
                override fun listFiles(): Array<File>? = arrayOf(guardedLater, second, first)
            }
        assertEquals("a", ComicDownloadStore.bookUuidByPathWord(root, "pw"))
    }

    @Test fun infoPathWordTakesPrecedenceOverLegacyManifest() {
        book("a", info = """{"comic":{"path_word":"info-pw"}}""", pathWord = "legacy-pw")
        assertNull(ComicDownloadStore.bookUuidByPathWord(temp.root, "legacy-pw"))
    }
}
