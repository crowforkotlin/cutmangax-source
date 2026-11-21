package com.crow.module_book.ui.viewmodel.comic

import android.content.Context
import com.crow.mangax.R as mangaR
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.DoublePageItem
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading
import com.crow.module_book.model.resp.comic_page.Content

/**
 * 双列模式的列表装配。
 *
 * 结构与 [PagerLoader] 完全一致：每章前面一个过渡页、后面一个过渡页，相邻章共用中间
 * 那一个。区别只有一处——每章的正文本应逐个 `Content` 塞进去，这里换成一「面」放两页
 * 的 [DoublePageItem]。
 *
 * 过渡页沿用 [ReaderPageLoading]，所以「上一章 / 下一章」的文字、重试按钮、左右分栏
 * 都由现成的 `book_comic_loading_horizontal_page_rv.xml` 负责，与单页模式观感一致。
 */
object DoublePageLoader {
    fun obtainDoublePages(
        context: Context,
        readerMappers: List<Pair<Int, ReaderContent>>,
        isReverse: Boolean,
        firstPageAlone: Boolean,
    ): MutableList<Any> {
        val out: MutableList<Any> = mutableListOf()
        if (readerMappers.isEmpty()) return out

        val noNextChapter = context.getString(R.string.book_no_next)
        val noPrevChapter = context.getString(R.string.book_no_prev)
        val loading = context.getString(mangaR.string.mangax_loading)

        readerMappers.forEachIndexed { index, pair ->
            val key = pair.first
            val value = pair.second
            val info = value.mChapterInfo
            val prevUuid = info.mPrevUUID.orEmpty()
            val nextUuid = info.mNextUUID
            val currentUuid = info.mChapterUuid
            val spreads = groupIntoSpreads(key, value.mPages, firstPageAlone)

            if (index == 0) {
                // 第一段正文之前的过渡页：左半是上一话，右半是本章。
                // 右到左时两侧对调——那一半文字在屏幕上的位置必须跟翻页方向一致。
                val prevMessage = if (prevUuid.isEmpty()) noPrevChapter else loading
                out.add(
                    if (isReverse) {
                        ReaderPageLoading(
                            mChapterID = key,
                            mChapterPagePos = 1,
                            mPrevMessage = info.mChapterName,
                            mNextMessage = prevMessage,
                            mPrevUuid = currentUuid,
                            mNextUuid = prevUuid,
                            mCurrentUuid = currentUuid,
                        )
                    } else {
                        ReaderPageLoading(
                            mChapterID = key,
                            mChapterPagePos = 1,
                            mPrevMessage = prevMessage,
                            mNextMessage = info.mChapterName,
                            mPrevUuid = prevUuid,
                            mNextUuid = currentUuid,
                            mCurrentUuid = currentUuid,
                        )
                    },
                )
            } else {
                // 两章之间只留一个过渡页：左半是前一章的章名，右半是本章的章名。
                // 不再沿用"复制上一章的收尾过渡页"的写法——那种写法会把章节 id 与
                // 两侧文字分别来自两个不同的章，翻回去时出现"上一话"指向下一章的情况。
                val prevName = readerMappers[index - 1].second.mChapterInfo.mChapterName
                val prevText = context.getString(R.string.book_prev_val, prevName)
                val nextText = context.getString(R.string.book_next_val, info.mChapterName)
                out.removeAt(out.size - 1)
                out.add(
                    if (isReverse) {
                        ReaderPageLoading(
                            mChapterID = key,
                            mChapterPagePos = 1,
                            mPrevMessage = nextText,
                            mNextMessage = prevText,
                            mPrevUuid = currentUuid,
                            mNextUuid = prevUuid,
                            mCurrentUuid = currentUuid,
                        )
                    } else {
                        ReaderPageLoading(
                            mChapterID = key,
                            mChapterPagePos = 1,
                            mPrevMessage = prevText,
                            mNextMessage = nextText,
                            mPrevUuid = prevUuid,
                            mNextUuid = currentUuid,
                            mCurrentUuid = currentUuid,
                        )
                    },
                )
            }

            out.addAll(spreads)
            // 本章之后的过渡页：左半是本章，右半是下一话（右到左同样对调）
            val thisText = context.getString(R.string.book_prev_val, info.mChapterName)
            val nextMessage = if (nextUuid.isEmpty()) noNextChapter else loading
            out.add(
                if (isReverse) {
                    ReaderPageLoading(
                        mChapterID = key,
                        mChapterPagePos = value.mPages.size.coerceAtLeast(1),
                        mPrevMessage = nextMessage,
                        mNextMessage = thisText,
                        mPrevUuid = nextUuid,
                        mNextUuid = currentUuid,
                        mCurrentUuid = currentUuid,
                    )
                } else {
                    ReaderPageLoading(
                        mChapterID = key,
                        mChapterPagePos = value.mPages.size.coerceAtLeast(1),
                        mPrevMessage = thisText,
                        mNextMessage = nextMessage,
                        mPrevUuid = currentUuid,
                        mNextUuid = nextUuid,
                        mCurrentUuid = currentUuid,
                    )
                },
            )
        }
        return out
    }

    /** 章节加载失败：把对应那一侧的过渡页换成可重试状态，逻辑同 [PagerLoader]。 */
    fun obtainErrorPages(pages: MutableList<Any>, isNext: Boolean?, isReverse: Boolean): MutableList<Any>? {
        if (pages.isEmpty()) return null
        if (isNext == true) {
            val last = pages.last()
            if (last is ReaderPageLoading) {
                pages.removeAt(pages.size - 1)
                pages.add(if (isReverse) last.copy(mPrevMessage = "", mLoadNext = false) else last.copy(mNextMessage = "", mLoadNext = true))
            }
        } else {
            val first = pages.first()
            if (first is ReaderPageLoading) {
                pages.removeAt(0)
                pages.add(0, if (isReverse) first.copy(mNextMessage = "", mLoadNext = true) else first.copy(mPrevMessage = "", mLoadNext = false))
            }
        }
        return pages
    }

    /**
     * 1 基页号 → 适配器下标。
     *
     * 与 [PagerLoader.obtainPagerPosition] 同样的算法，只是「每章占几项」从页数换成了
     * 双列面数。恢复进度时调用：数据库里存的是页号，列表里排的是面。
     */
    fun obtainDoublePosition(
        chapterId: Int,
        readerMappers: List<Pair<Int, ReaderContent>>,
        pageNumber: Int,
        firstPageAlone: Boolean,
    ): Int {
        if (readerMappers.size == 1) {
            // 前面还有一个过渡页，所以适配器下标 = 面下标 + 1
            return 1 + spreadIndexOfPage(readerMappers.first().second.mPages.size, pageNumber, firstPageAlone)
        }
        // 第一个章节的正文前面有一个过渡页，所以基准是 1
        var total = 1
        readerMappers.forEach { pair ->
            if (pair.first == chapterId) {
                return total + spreadIndexOfPage(pair.second.mPages.size, pageNumber, firstPageAlone)
            }
            total += spreadCount(pair.second.mPages.size, firstPageAlone) + 1
        }
        return 0
    }

    /** 一章的页数 → 展开后占几「面」。 */
    fun spreadCount(pageSize: Int, firstPageAlone: Boolean): Int {
        if (pageSize <= 0) return 0
        return if (firstPageAlone) 1 + (pageSize - 1 + 1) / 2 else (pageSize + 1) / 2
    }

    /** 页号（1 基）落在第几面（0 基）。 */
    private fun spreadIndexOfPage(pageSize: Int, pageNumber: Int, firstPageAlone: Boolean): Int {
        if (pageSize <= 0) return 0
        val page = pageNumber.coerceIn(1, pageSize)
        if (!firstPageAlone) return (page - 1) / 2
        if (page == 1) return 0
        return 1 + (page - 2) / 2
    }

    /** 按「首页单独显示」把一章的页两两分组。 */
    private fun groupIntoSpreads(
        chapterId: Int,
        pages: List<Content>,
        firstPageAlone: Boolean,
    ): List<DoublePageItem> {
        if (pages.isEmpty()) return emptyList()
        val out = ArrayList<DoublePageItem>(pages.size / 2 + 1)
        var index = 0
        if (firstPageAlone) {
            out.add(DoublePageItem(chapterId, pages[0].mChapterPagePos + 1, listOf(pages[0])))
            index = 1
        }
        while (index < pages.size) {
            val first = pages[index]
            val second = pages.getOrNull(index + 1)
            out.add(
                DoublePageItem(
                    mChapterID = chapterId,
                    mChapterPagePos = first.mChapterPagePos + 1,
                    mPages = if (second != null) listOf(first, second) else listOf(first),
                ),
            )
            index += 2
        }
        return out
    }
}
