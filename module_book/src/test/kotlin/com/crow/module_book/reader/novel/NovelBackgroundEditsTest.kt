package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelBackgroundEditsTest {
    private class Storage(
        var raw: String? = null,
    ) {
        var reads = 0
        var failWrite = false

        fun cache() =
            NovelBackgroundEditCache(
                read = {
                    reads++
                    raw
                },
                write = {
                    if (failWrite) {
                        false
                    } else {
                        raw = it
                        true
                    }
                },
            )
    }

    @Test
    fun editsNormalizeAndSurviveSwitchingAndReload() {
        val storage = Storage()
        val cache = storage.cache()
        val extreme = NovelBackgroundEdit(zoom = 999, horizontal = -999, vertical = 999, brightness = 999, blur = -1)
        assertTrue(cache.save(path(1), extreme))
        assertTrue(cache.save(path(2), NovelBackgroundEdit(blur = 9)))
        assertEquals(extreme.normalized(), cache.get(path(1)))
        assertEquals(NovelBackgroundEdit(blur = 9), cache.get(path(2)))
        assertEquals(1, storage.reads)
        assertFalse(requireNotNull(storage.raw).contains("/private"))
        val restored = storage.cache()
        assertEquals(extreme.normalized(), restored.get(path(1)))
        restored.remove(path(1))
        assertEquals(NovelBackgroundEdit(), restored.get(path(1)))
        assertEquals(NovelBackgroundEdit(blur = 9), restored.get(path(2)))
    }

    @Test
    fun seventhImageCanBeEditedBeforeAndAfterRetention() {
        val cache = Storage().cache()
        for (index in 1..6) assertTrue(cache.save(path(index), NovelBackgroundEdit(zoom = 100 + index)))
        assertTrue(cache.save(path(7), NovelBackgroundEdit(zoom = 150)))
        assertEquals(NovelBackgroundEdit(), cache.get(path(1)))
        cache.retain((2..7).map(::path))
        assertEquals(NovelBackgroundEdit(zoom = 150), cache.get(path(7)))
        cache.retain(listOf(path(7)))
        assertEquals(NovelBackgroundEdit(), cache.get(path(2)))
        assertTrue(cache.save(path(7), NovelBackgroundEdit(blur = 2)))
        assertEquals(NovelBackgroundEdit(blur = 2), cache.get(path(7)))
    }

    @Test
    fun invalidDataAndExternalUrisAreIgnored() {
        val storage = Storage("{broken")
        assertEquals(NovelBackgroundEdit(), storage.cache().get(path(1)))
        storage.raw = "x".repeat(100_000)
        assertEquals(NovelBackgroundEdit(), storage.cache().get(path(1)))
        storage.raw = """{"content://secret":{"zoom":120},"bad":{"zoom":1},"${key(1)}":{"zoom":999}}"""
        val cache = storage.cache()
        assertEquals(NovelBackgroundEdit(zoom = 300), cache.get(path(1)))
        assertEquals(NovelBackgroundEdit(), cache.get("content://reader/cover"))
        assertFalse(cache.save("content://reader/cover", NovelBackgroundEdit(zoom = 120)))
        assertTrue(cache.save("/private/novel_bg/background.img", NovelBackgroundEdit(blur = 3)))
        assertFalse(requireNotNull(storage.raw).contains("secret"))
        assertEquals(NovelBackgroundEdit(blur = 3), cache.get("file:///private/novel_bg/background.img"))
    }

    @Test
    fun failedWriteKeepsPreviousValues() {
        val storage = Storage()
        val cache = storage.cache()
        assertTrue(cache.save(path(1), NovelBackgroundEdit(zoom = 120)))
        storage.failWrite = true
        assertFalse(cache.save(path(1), NovelBackgroundEdit(zoom = 150)))
        cache.remove(path(1))
        cache.retain(emptyList())
        assertEquals(NovelBackgroundEdit(zoom = 120), cache.get(path(1)))
    }

    private fun key(index: Int): String = "00000000-0000-4000-8000-${index.toString().padStart(12, '0')}"

    private fun path(index: Int): String = "/private/novel_bg/${key(index)}"
}
