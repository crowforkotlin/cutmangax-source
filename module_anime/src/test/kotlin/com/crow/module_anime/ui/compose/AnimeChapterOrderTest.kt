package com.crow.module_anime.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 剧集倒序展示的索引映射测试。
 *
 * 倒序只改变显示下标到源下标的映射，源列表本身保持不变；
 * 点击回传的始终是源下标，首播固定为源位置 0，不受排序影响。
 */
class AnimeChapterOrderTest {
    @Test
    fun ascendingOrderKeepsSourceIndex() {
        val count = 5
        for (displayIndex in 0 until count) {
            assertEquals(
                displayIndex,
                animeChapterSourceIndex(displayIndex, count, descending = false),
            )
        }
    }

    @Test
    fun descendingOrderMapsDisplayIndexToReversedSourceIndex() {
        val count = 4
        assertEquals(3, animeChapterSourceIndex(0, count, descending = true))
        assertEquals(2, animeChapterSourceIndex(1, count, descending = true))
        assertEquals(1, animeChapterSourceIndex(2, count, descending = true))
        assertEquals(0, animeChapterSourceIndex(3, count, descending = true))
    }

    @Test
    fun descendingOrderCoversEverySourceIndexOnce() {
        val count = 7
        val mapped = (0 until count).map { animeChapterSourceIndex(it, count, descending = true) }
        assertEquals((0 until count).toList(), mapped.sorted())
        assertEquals((0 until count).toList(), mapped.reversed())
    }

    @Test
    fun descendingDisplayReadsOriginalListWithoutCopying() {
        val source = listOf("第 1 话", "第 2 话", "第 3 话")
        val displayed =
            source.indices.map { displayIndex ->
                val sourceIndex =
                    animeChapterSourceIndex(displayIndex, source.size, descending = true)
                source[sourceIndex] to sourceIndex
            }
        assertEquals(
            listOf("第 3 话" to 2, "第 2 话" to 1, "第 1 话" to 0),
            displayed,
        )
        assertEquals(listOf("第 1 话", "第 2 话", "第 3 话"), source)
    }

    @Test
    fun singleChapterAlwaysMapsToFirstSourcePosition() {
        assertEquals(0, animeChapterSourceIndex(0, 1, descending = false))
        assertEquals(0, animeChapterSourceIndex(0, 1, descending = true))
    }
}
