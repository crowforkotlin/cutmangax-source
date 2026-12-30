package com.crow.module_book.benchmark

import com.crow.module_book.reader.novel.NovelMeasuredLine
import com.crow.module_book.reader.novel.NovelMeasuredParagraph
import com.crow.module_book.reader.novel.NovelPaginationCore
import com.crow.module_book.reader.novel.NovelParagraphMeasurer
import com.crow.module_book.ui.compose.DownloadRow
import com.crow.module_book.ui.compose.DownloadSortOrder
import com.crow.module_book.ui.compose.filterAndSortDownloadRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.ceil

class BookPerformanceBenchmarkTest {
    private val measurer =
        NovelParagraphMeasurer { text, _ ->
            val count = maxOf(1, (text.length + 29) / 30)
            val lines =
                List(count) { index ->
                    NovelMeasuredLine(index * 24f, 24f, index * 30, minOf(text.length, (index + 1) * 30))
                }
            NovelMeasuredParagraph(count * 24f, lines)
        }

    @Test
    fun readingPagination() {
        assumeTrue(System.getenv("CMX_BENCHMARK") == "1")
        val paragraphs = List(1000) { index -> "合成段落$index".repeat(30) }

        fun paginate() = NovelPaginationCore.paginate(paragraphs, measurer, 600, 720, 2, 8f, true)

        val pages = paginate()
        assertTrue(pages.size > 1)
        assertEquals(0, pages.first().start.paragraphIndex)
        val last = pages.last().start
        assertEquals(
            pages.lastIndex,
            NovelPaginationCore.pageIndexForLocation(pages, last.paragraphIndex, last.charOffset),
        )
        measure("reading-pagination") { paginate().size }
    }

    @Test
    fun downloadLibrary() {
        assumeTrue(System.getenv("CMX_BENCHMARK") == "1")
        val rows =
            List(10000) { index ->
                DownloadRow(
                    key = "key-$index",
                    title = if (index % 2 == 0) "匹配 $index" else "其他 $index",
                    cover = null,
                    pathword = "path-$index",
                    isComic = true,
                    totalBytes = ((index * 7919) % 10000).toLong(),
                )
            }

        fun filtered() = filterAndSortDownloadRows(rows, "匹配", DownloadSortOrder.SIZE_DESC)

        val result = filtered()
        assertEquals(5000, result.size)
        assertEquals("key-4642", result.first().key)
        assertEquals("key-0", result.last().key)
        measure("download-filter-sort") { filtered().size }
    }

    private fun measure(
        name: String,
        operation: () -> Int,
    ) {
        repeat(5) { consume(operation()) }
        val samples = LongArray(30)
        for (index in samples.indices) {
            val start = System.nanoTime()
            val result = operation()
            samples[index] = System.nanoTime() - start
            consume(result)
        }
        samples.sort()

        fun percentile(p: Double) = samples[(ceil(p * samples.size).toInt() - 1).coerceIn(samples.indices)]
        println("CMXBench benchmark=$name rounds=${samples.size} p50_ns=${percentile(0.50)} p95_ns=${percentile(0.95)}")
    }

    private fun consume(value: Int) {
        sink = value
    }

    companion object {
        @Volatile
        private var sink = 0
    }
}
