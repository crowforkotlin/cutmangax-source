package com.crow.module_book.ui.compose

import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.network.BookRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 每组独立缓存，按接口上限取数，避免跨越第 500 话后仍对首批数据切片。 */
internal class DownloadChapterCatalog(
    private val fetch: suspend (offset: Int, limit: Int) -> ComicChapterResp,
) {
    private val blocks = sortedMapOf<Int, List<ComicChapterResult>>()
    private val loadedIds = mutableSetOf<String>()
    var total = 0
        private set

    val pageCount: Int get() = if (total == 0) 0 else (total - 1) / PAGE_SIZE + 1
    val complete: Boolean get() = total > 0 && loadedIds.size == total

    fun loadedChapters(): List<ComicChapterResult> = blocks.values.flatten()

    suspend fun page(index: Int): List<ComicChapterResult> {
        require(index == 0 || index in 0 until pageCount)
        val offset = index * PAGE_SIZE
        val start = offset / BLOCK_SIZE * BLOCK_SIZE
        return block(start).drop(offset - start).take(PAGE_SIZE)
    }

    suspend fun all(): List<ComicChapterResult> {
        block(0)
        for (start in BLOCK_SIZE until total step BLOCK_SIZE) block(start)
        check(complete)
        return loadedChapters()
    }

    private suspend fun block(start: Int): List<ComicChapterResult> {
        blocks[start]?.let { return it }
        val rows = mutableListOf<ComicChapterResult>()
        val ids = mutableSetOf<String>()
        var expected = total
        do {
            val offset = start + rows.size
            val limit = if (expected == 0) BLOCK_SIZE else minOf(BLOCK_SIZE - rows.size, expected - offset)
            val response = fetch(offset, limit)
            currentCoroutineContext().ensureActive()
            if (expected == 0) expected = response.mTotal
            check(response.mTotal == expected && response.mOffset == offset)
            check(response.mList.size in 1..limit && response.mList.size <= expected - offset)
            for (chapter in response.mList) {
                val id = chapter.uuid
                check(!id.isNullOrBlank() && id !in loadedIds && ids.add(id))
            }
            // 短页按实收数量续取，整批成功才写入缓存，重试时不会跳过缺失的章节。
            rows.addAll(response.mList)
        } while (rows.size < BLOCK_SIZE && start + rows.size < expected)
        total = expected
        blocks[start] = rows
        loadedIds.addAll(ids)
        return rows
    }

    companion object {
        const val PAGE_SIZE = 100
        private const val BLOCK_SIZE = BookRepository.CHAPTER_LIMIT_MAX
    }
}

/** 用章节标识保存选择，跳页后仍按目录顺序入队。 */
internal data class ChapterSelection(
    val ids: Set<String> = emptySet(),
) {
    fun toggle(id: String): ChapterSelection = ChapterSelection(if (id in ids) ids - id else ids + id)

    fun excluding(downloaded: Set<String>): ChapterSelection = ChapterSelection(ids - downloaded)

    fun inOrder(catalog: DownloadChapterCatalog): List<ComicChapterResult> =
        catalog.loadedChapters().filter { it.uuid in ids }

    companion object {
        fun all(
            catalog: DownloadChapterCatalog,
            downloaded: Set<String>,
        ): ChapterSelection {
            check(catalog.complete)
            return ChapterSelection(catalog.loadedChapters().mapNotNullTo(mutableSetOf()) { it.uuid } - downloaded)
        }
    }
}
