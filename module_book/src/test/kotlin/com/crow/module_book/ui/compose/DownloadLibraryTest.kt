package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DownloadLibraryTest {
    private fun row(
        key: String,
        title: String = key,
        pathword: String = "",
        bytes: Long = 0L,
    ): DownloadRow =
        DownloadRow(
            key = key,
            title = title,
            cover = null,
            pathword = pathword,
            isComic = true,
            totalBytes = bytes,
        )

    @Test
    fun filterTrimsAndIgnoresCaseForTitleAndPathword() {
        val rows =
            listOf(
                row("1", title = "  Alpha  ", pathword = "p1"),
                row("2", title = "Beta", pathword = "  PathWord  "),
                row("3", title = "Gamma", pathword = "other"),
            )
        assertEquals(listOf("1"), filterDownloadRows(rows, "  ALPHA ").map { it.key })
        assertEquals(listOf("2"), filterDownloadRows(rows, "pathword").map { it.key })
        assertSame(rows, filterDownloadRows(rows, "   "))
    }

    @Test
    fun defaultOrderKeepsSnapshotOrder() {
        val rows = listOf(row("b", bytes = 1L), row("a", bytes = 9L), row("c", bytes = 5L))
        assertSame(rows, sortDownloadRows(rows, DownloadSortOrder.DEFAULT))
        assertSame(rows, filterAndSortDownloadRows(rows, "", DownloadSortOrder.DEFAULT))
    }

    @Test
    fun nameAscendingIgnoresCaseAndKeepsTiesStable() {
        val rows =
            listOf(
                row("a", title = "beta"),
                row("b", title = " Alpha "),
                row("c", title = "ALPHA"),
                row("d", title = "Gamma"),
            )
        assertEquals(
            listOf("b", "c", "a", "d"),
            sortDownloadRows(rows, DownloadSortOrder.NAME_ASC).map { it.key },
        )
    }

    @Test
    fun sizeDescendingKeepsTiesStableAndAvoidsOverflow() {
        val rows =
            listOf(
                row("min", bytes = Long.MIN_VALUE),
                row("max", bytes = Long.MAX_VALUE),
                row("tie1", bytes = 10L),
                row("tie2", bytes = 10L),
            )
        assertEquals(
            listOf("max", "tie1", "tie2", "min"),
            sortDownloadRows(rows, DownloadSortOrder.SIZE_DESC).map { it.key },
        )
    }

    @Test
    fun filterThenSortUsesFilteredRowsOnly() {
        // 第四条名称靠前且容量更高但两字段均不含 series，用于验证过滤先于排序且不匹配行不参与排序。
        val rows =
            listOf(
                row("1", title = "Series B", pathword = "comic-b", bytes = 30L),
                row("2", title = "Series A", pathword = "novel-a", bytes = 10L),
                row("3", title = "Other", pathword = "series-c", bytes = 50L),
                row("4", title = "Alpha", pathword = "unrelated-d", bytes = 100L),
            )
        // pathword=series-c 也命中过滤，名称升序为 Other、Series A、Series B。
        assertEquals(
            listOf("3", "2", "1"),
            filterAndSortDownloadRows(rows, " SERIES ", DownloadSortOrder.NAME_ASC).map { it.key },
        )
        // 容量降序为 50、30、10，对照行 100 因不匹配被过滤。
        assertEquals(
            listOf("3", "1", "2"),
            filterAndSortDownloadRows(rows, " series ", DownloadSortOrder.SIZE_DESC).map { it.key },
        )
    }
}
