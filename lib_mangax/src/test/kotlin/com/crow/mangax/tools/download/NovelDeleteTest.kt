package com.crow.mangax.tools.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class NovelDeleteTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun deleteOnlyChild() {
        val root = temp.newFolder("downloads")
        val keep = root.resolve("keep").apply { mkdir() }
        val book = root.resolve("book").apply { mkdir() }
        listOf("", ".", "..", " ").forEach {
            assertFalse(NovelDownloadStore.deleteChild(root, it))
        }
        assertTrue(NovelDownloadStore.deleteChild(root, "book"))
        assertFalse(book.exists())
        assertTrue(keep.exists())
    }

    @Test fun deleteBookWithAliasedRoot() {
        val root = temp.newFolder("book-downloads")
        val keep = root.resolve("keep").apply { mkdir() }
        val book = root.resolve("book")
        writeFile(book.resolve("vol1/volume.txt"))
        val alias = aliasOf(root, ".")
        assertTrue(NovelDownloadStore.deleteBook(alias, "book"))
        assertFalse(book.exists())
        assertTrue(keep.exists())
    }

    @Test fun deleteVolumeWithAliasedRootAndCleanup() {
        val root = temp.newFolder("volume-downloads")
        val alias = aliasOf(root, "sub/..")
        val book = root.resolve("book")
        val vol1 = book.resolve("vol1")
        val vol2 = book.resolve("vol2")
        writeFile(vol1.resolve("volume.txt"))
        writeFile(vol2.resolve("volume.txt"))
        writeFile(book.resolve("book.json"))
        writeFile(book.resolve("info.json"))

        assertTrue(NovelDownloadStore.deleteVolume(alias, "book", "vol1"))
        assertFalse(vol1.exists())
        assertTrue(vol2.resolve("volume.txt").isFile)

        assertTrue(NovelDownloadStore.deleteVolume(alias, "book", "vol2"))
        assertFalse(vol2.exists())
        assertFalse(book.exists())
    }

    @Test fun keepLegalNamesCompatible() {
        val root = temp.newFolder("legal-names")
        val book = root.resolve("book.v1-a_b")
        writeFile(book.resolve("vol.1-x/volume.txt"))
        assertTrue(NovelDownloadStore.deleteVolume(root, "book.v1-a_b", "vol.1-x"))
        assertFalse(book.exists())
    }

    @Test fun rejectIllegalNames() {
        val root = temp.newFolder("illegal-downloads")
        val book = root.resolve("book")
        val volume = book.resolve("vol")
        writeFile(volume.resolve("volume.txt"))
        val sanitisedBook = root.resolve("a_b")
        writeFile(sanitisedBook.resolve("vol/volume.txt"))
        val invalidNames = listOf("", " ", "\t", ".", "..", "a/b", "a\\b", "a\u0000b", "book/../book")

        invalidNames.forEach { raw ->
            assertFalse(NovelDownloadStore.deleteChild(root, raw))
            assertFalse(NovelDownloadStore.deleteBook(root, raw))
            assertFalse(NovelDownloadStore.deleteVolume(root, raw, "vol"))
        }
        assertTrue(volume.resolve("volume.txt").isFile)
        assertTrue(sanitisedBook.resolve("vol/volume.txt").isFile)

        invalidNames.forEach { raw ->
            assertFalse(NovelDownloadStore.deleteVolume(root, "book", raw))
        }
        assertTrue(volume.resolve("volume.txt").isFile)
    }

    @Test fun rejectSymlinkedBookAndVolume() {
        val root = temp.newFolder("link-downloads")
        val outside = temp.newFolder("link-outside")
        val externalBook = outside.resolve("book")
        val externalVolume = externalBook.resolve("vol")
        writeFile(externalVolume.resolve("volume.txt"))

        val bookLink = root.resolve("bookLink")
        assumeTrue("当前文件系统不支持创建符号链接", createSymlink(bookLink, externalBook))
        assertFalse(NovelDownloadStore.deleteChild(root, "bookLink"))
        assertFalse(NovelDownloadStore.deleteBook(root, "bookLink"))
        assertFalse(NovelDownloadStore.deleteVolume(root, "bookLink", "vol"))
        assertTrue(externalVolume.resolve("volume.txt").isFile)

        val realBook = root.resolve("realBook")
        realBook.mkdirs()
        val volumeLink = realBook.resolve("volLink")
        assumeTrue("当前文件系统不支持创建符号链接", createSymlink(volumeLink, externalVolume))
        assertFalse(NovelDownloadStore.deleteVolume(root, "realBook", "volLink"))
        assertTrue(externalVolume.resolve("volume.txt").isFile)
    }

    @Test fun deleteDoesNotFollowNestedLinks() {
        val root = temp.newFolder("nested-downloads")
        val outside = temp.newFolder("nested-outside")
        writeFile(outside.resolve("secret.txt"))
        val book = root.resolve("book")
        val vol1 = book.resolve("vol1")
        val vol2 = book.resolve("vol2")
        val otherBook = root.resolve("other")
        writeFile(vol1.resolve("volume.txt"))
        writeFile(vol2.resolve("keep.txt"))
        writeFile(book.resolve("keep.txt"))
        writeFile(otherBook.resolve("keep.txt"))
        val links =
            listOf(
                vol1.resolve("toVol2") to vol2,
                vol1.resolve("toOutside") to outside,
                book.resolve("toOther") to otherBook,
            )
        assumeTrue("当前文件系统不支持创建符号链接", links.all { (link, target) -> createSymlink(link, target) })

        assertTrue(NovelDownloadStore.deleteVolume(root, "book", "vol1"))
        assertFalse(vol1.exists())
        assertTrue(vol2.resolve("keep.txt").isFile)
        assertTrue(outside.resolve("secret.txt").isFile)

        assertTrue(NovelDownloadStore.deleteBook(root, "book"))
        assertFalse(book.exists())
        assertTrue(otherBook.resolve("keep.txt").isFile)
        assertTrue(outside.resolve("secret.txt").isFile)
    }

    private fun aliasOf(
        root: File,
        suffix: String,
    ): File {
        File(root, "sub").mkdirs()
        return File(root, suffix)
    }

    private fun writeFile(file: File) {
        file.parentFile.mkdirs()
        file.writeText("data")
    }

    private fun createSymlink(
        link: File,
        target: File,
    ): Boolean =
        runCatching {
            Files.createSymbolicLink(link.toPath(), target.absoluteFile.toPath())
            true
        }.getOrDefault(false)
}
