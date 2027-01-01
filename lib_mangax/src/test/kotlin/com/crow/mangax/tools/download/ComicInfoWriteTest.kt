package com.crow.mangax.tools.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ComicInfoWriteTest {
    @get:Rule
    val temp = TemporaryFolder()

    // 桌面文件系统的 renameTo 覆盖语义与 Android 不同，测试显式使用原子替换。
    private fun publish(
        source: File,
        target: File,
    ): Boolean {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        return true
    }

    private fun publishConcurrent(
        source: File,
        target: File,
    ): Boolean {
        // Windows 的文件共享冲突可能暂时拒绝原子替换。
        repeat(200) { attempt ->
            try {
                return publish(source, target)
            } catch (error: AccessDeniedException) {
                if (!System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true) || attempt == 199) {
                    throw AssertionError("Atomic replacement failed", error)
                }
                Thread.sleep(2)
            } catch (error: IOException) {
                throw AssertionError("Atomic replacement failed", error)
            }
        }
        throw AssertionError("Atomic replacement retry exhausted")
    }

    @Test
    fun defaultPublicationPreservesCompleteChineseJsonOnReplacement() {
        val root = temp.newFolder()
        val book = File(root, "book")
        val target = File(book, "comic.json")
        val old = """{"comic":{"name":"旧漫画"}}"""
        val updated = """{"comic":{"name":"新漫画"}}"""
        assertTrue(ComicDownloadStore.writeInfo(root, "book", old))
        assertEquals(old, target.readText(Charsets.UTF_8))

        // 桌面系统可能拒绝覆盖已有文件，失败时正式文件仍须保持完整。
        val probe = File(book, "probe")
        val existing = File(book, "existing")
        probe.writeText("新")
        existing.writeText("旧")
        val canReplace = probe.renameTo(existing)
        probe.delete()
        existing.delete()
        assertEquals(canReplace, ComicDownloadStore.writeInfo(root, "book", updated))
        assertEquals(if (canReplace) updated else old, target.readText(Charsets.UTF_8))
        assertEquals(listOf("comic.json"), book.list()!!.toList())
    }

    @Test
    fun deletedBookCannotPublishAnOldTemporaryFile() {
        val root = temp.newFolder()
        val book = File(root, "book")
        assertTrue(ComicDownloadStore.writeInfo(root, "book", "旧详情"))
        val saved =
            ComicDownloadStore.writeInfo(root, "book", "新详情", writeTemporary = { file, text ->
                file.writeText(text)
                assertTrue(book.deleteRecursively())
                assertTrue(book.mkdir())
            })
        assertFalse(saved)
        assertFalse(File(book, "comic.json").exists())
        assertTrue(book.list()!!.isEmpty())
    }

    @Test
    fun passiveUpdateDoesNotCreateMissingBook() {
        val root = temp.newFolder()
        assertFalse(ComicDownloadStore.writeInfo(root, "book", "详情", createIfMissing = false))
        assertFalse(File(root, "book").exists())
        assertTrue(ComicDownloadStore.writeInfo(root, "book", "详情"))
        assertEquals("详情", File(root, "book/comic.json").readText())
    }

    @Test
    fun failedWriteAndPublishPreservePreviousInfoAndRemoveTemporaryFiles() {
        val root = temp.newFolder()
        val book = File(root, "book")
        val target = File(book, "comic.json")
        assertTrue(ComicDownloadStore.writeInfo(root, "book", "旧详情", publish = ::publish))

        assertFalse(
            ComicDownloadStore.writeInfo(root, "book", "新详情", writeTemporary = { file, _ ->
                file.writeText("部分")
                throw IOException("写入失败")
            }, publish = ::publish),
        )
        assertEquals("旧详情", target.readText())
        assertFalse(ComicDownloadStore.writeInfo(root, "book", "新详情", publish = { _, _ -> false }))
        assertEquals("旧详情", target.readText())
        assertEquals(listOf("comic.json"), book.list()!!.toList())

        assertTrue(ComicDownloadStore.writeInfo(root, "book", "完整的新详情", publish = ::publish))
        assertEquals("完整的新详情", target.readText())
        assertEquals(listOf("comic.json"), book.list()!!.toList())
    }

    @Test
    fun concurrentWritersAndReadersSeeOnlyCompleteVersions() {
        val root = temp.newFolder()
        val versions = (0..3).map { "版本$it:" + ('a' + it).toString().repeat(32_000) }
        val target = File(root, "book/comic.json")
        assertTrue(ComicDownloadStore.writeInfo(root, "book", versions.first(), publish = ::publishConcurrent))
        val executor = Executors.newFixedThreadPool(5)
        val start = CountDownLatch(1)
        try {
            val writers =
                versions.map { version ->
                    executor.submit(
                        Callable {
                            start.await()
                            repeat(20) {
                                assertTrue(ComicDownloadStore.writeInfo(root, "book", version, publish = ::publishConcurrent))
                            }
                        },
                    )
                }
            val reader =
                executor.submit(
                    Callable {
                        start.await()
                        repeat(300) { assertTrue(Files.readAllBytes(target.toPath()).toString(Charsets.UTF_8) in versions) }
                    },
                )
            start.countDown()
            writers.forEach { it.get(30, TimeUnit.SECONDS) }
            reader.get(30, TimeUnit.SECONDS)
            assertEquals(listOf("comic.json"), requireNotNull(target.parentFile).list()!!.toList())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun rejectsLinkedBookDirectoryAndTarget() {
        val root = temp.newFolder()
        val outside = temp.newFolder()
        val linked = File(root, "book")
        try {
            Files.createSymbolicLink(linked.toPath(), outside.toPath())
        } catch (error: Exception) {
            assumeNoException(error)
        }
        assertFalse(ComicDownloadStore.writeInfo(root, "book", "详情", publish = ::publish))
        assertFalse(File(outside, "comic.json").exists())
        Files.delete(linked.toPath())
        assertTrue(linked.mkdir())
        val original = File(outside, "original").apply { writeText("保留") }
        Files.createSymbolicLink(File(linked, "comic.json").toPath(), original.toPath())
        assertFalse(ComicDownloadStore.writeInfo(root, "book", "详情", publish = ::publish))
        assertEquals("保留", original.readText())
    }
}
