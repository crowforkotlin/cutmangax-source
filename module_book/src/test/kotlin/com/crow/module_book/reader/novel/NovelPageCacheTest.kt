package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class NovelPageCacheTest {
    private fun page(offset: Int): NovelPage =
        NovelPage(
            columns = emptyList(),
            start = NovelPageStart(0, offset),
        )

    @Test
    fun getOrPutReusesSameChapterContentAndLayoutOnly() {
        val cache = NovelPageCache(maxEntries = 8)
        var produced = 0
        val first =
            cache.getOrPut(1, "content-a", "layout-1") {
                produced++
                listOf(page(1))
            }
        val second =
            cache.getOrPut(1, "content-a", "layout-1") {
                produced++
                listOf(page(2))
            }
        assertEquals(1, produced)
        assertSame(first, second)

        // 正文内容变化：旧缓存不能命中
        val changedContent =
            cache.getOrPut(1, "content-b", "layout-1") {
                produced++
                listOf(page(3))
            }
        assertEquals(2, produced)
        assertEquals(3, changedContent.single().start.charOffset)

        // 版式变化：旧缓存不能命中
        val changedLayout =
            cache.getOrPut(1, "content-b", "layout-2") {
                produced++
                listOf(page(4))
            }
        assertEquals(3, produced)
        assertEquals(4, changedLayout.single().start.charOffset)
        assertNotNull(cache.get(1, "content-a", "layout-1"))
        assertNull(cache.get(1, "content-a", "layout-2"))
    }

    @Test
    fun cacheIsBoundedAndEvictsLeastRecentlyUsed() {
        val cache = NovelPageCache(maxEntries = 3)
        cache.put(0, "c", "l", listOf(page(0)))
        cache.put(1, "c", "l", listOf(page(1)))
        cache.put(2, "c", "l", listOf(page(2)))
        // 访问 0 使其变为最近使用，下一次淘汰应移除 1
        assertNotNull(cache.get(0, "c", "l"))
        cache.put(3, "c", "l", listOf(page(3)))
        assertEquals(3, cache.size())
        assertNotNull(cache.get(0, "c", "l"))
        assertNull(cache.get(1, "c", "l"))
        assertNotNull(cache.get(2, "c", "l"))
        assertNotNull(cache.get(3, "c", "l"))
    }

    @Test
    fun retainLayoutAndInvalidateChapterDropStaleEntries() {
        val cache = NovelPageCache(maxEntries = 8)
        cache.put(1, "c1", "layout-old", listOf(page(1)))
        cache.put(2, "c2", "layout-old", listOf(page(2)))
        cache.put(1, "c1", "layout-new", listOf(page(3)))
        cache.put(2, "c2", "layout-new", listOf(page(4)))
        assertEquals(4, cache.size())

        cache.retainLayout("layout-new")
        assertEquals(2, cache.size())
        assertNull(cache.get(1, "c1", "layout-old"))
        assertNull(cache.get(2, "c2", "layout-old"))
        assertNotNull(cache.get(1, "c1", "layout-new"))
        assertNotNull(cache.get(2, "c2", "layout-new"))

        cache.put(1, "c1-new", "layout-new", listOf(page(5)))
        cache.invalidateChapter(1, keepContentKey = "c1-new")
        assertEquals(2, cache.size())
        assertNull(cache.get(1, "c1", "layout-new"))
        assertNotNull(cache.get(1, "c1-new", "layout-new"))
        assertNotNull(cache.get(2, "c2", "layout-new"))
    }
}
