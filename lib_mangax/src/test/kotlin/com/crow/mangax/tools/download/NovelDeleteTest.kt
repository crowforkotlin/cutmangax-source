package com.crow.mangax.tools.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
}
