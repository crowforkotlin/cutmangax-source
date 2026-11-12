package com.crow.module_book.ui.viewmodel.comic

import android.content.Context
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.model.entity.comic.reader.ReaderLoading
import com.crow.mangax.R as mangaR

/**
 * ● StandardLoader
 *
 * ● 2024/3/9 00:47
 * @author crowforkotlin
 * @formatter:on
 */
object StripPageLoader {

    fun obtainStripPages(context: Context, readerMappers: List<Pair<Int, ReaderContent>>) : MutableList<Any> {
        val pages: MutableList<Any> = mutableListOf()
        val noNextChapter = context.getString(R.string.book_no_next)
        val noLastChapter = context.getString(R.string.book_no_prev)
        val loading = context.getString(mangaR.string.mangax_loading)
        val entriesLastIndex = readerMappers.size - 1
        readerMappers.forEachIndexed { index, pair ->
            val key = pair.first
            val value = pair.second
            val info = value.mChapterInfo!!
            val nextChapter = context.getString(R.string.book_next_val, info.mChapterName)
            val lastChapter = context.getString(R.string.book_prev_val, info.mChapterName)
            val prev = info.mPrevUUID
            val next = info.mNextUUID
            val current = info.mChapterUuid
            val loadingStartPos = 1
            val page = value.mPages
            val pageSize = page.size
            if (pages.isEmpty()) {
                if(prev == null) {
                    pages.add(ReaderLoading(key, loadingStartPos, noLastChapter, "", next.orEmpty(), current.orEmpty()))
                } else {
                    pages.add(ReaderLoading(key, loadingStartPos, loading, prev.orEmpty(), next.orEmpty(), current.orEmpty()))
                }
            }
            pages.add(ReaderLoading(key, loadingStartPos, nextChapter, prev.orEmpty(), next.orEmpty(), current.orEmpty()))
            pages.addAll(page)
            pages.add(ReaderLoading(key, pageSize, lastChapter, prev.orEmpty(), next.orEmpty(), current.orEmpty()))
            if (entriesLastIndex == 0 || entriesLastIndex == index) {
                if (next == null) {
                    pages.add(ReaderLoading(key, pageSize, noNextChapter, prev.orEmpty(), "", current.orEmpty()))
                } else {
                    pages.add(ReaderLoading(key, pageSize, loading, prev.orEmpty(), next.orEmpty(), current.orEmpty()))
                }
            }
        }
        return pages
    }

    fun obtainErrorPages(pages: MutableList<Any>, isNext: Boolean?): MutableList<Any>? {
        if (pages.isEmpty()) return null
        if (isNext == true) {
            val last = pages.last()
            if (last is ReaderLoading) {
                pages.removeAt(pages.size - 1)
                pages.add(last.copy(mMessage = "", mLoadNext = true, mStateComplete = !last.mStateComplete))
            }
        } else {
            val first = pages.first()
            if (first is ReaderLoading) {
                pages.removeAt(0)
                pages.add(0, first.copy(mMessage = "", mLoadNext = false, mStateComplete = !first.mStateComplete))
            }
        }
        return pages
    }

    fun obtainCurrentPos(chapterId: Int, pages: List<Pair<Int, ReaderContent>>, position: Int): Int {
        val pageSize = pages.size
        if (pageSize == 1) {
            return position + 1
        } else {
            var pos = 0
            var total = 0
            pages.apply {
                forEachIndexed { _, pair ->
                    if (chapterId == pair.first) {
                        return@apply
                    }
                    total += pair.second.mPages.size + 2
                }
            }
            pos += total + position + 1
            return pos
        }
    }
}