package com.crow.module_book.ui.viewmodel.comic

import android.content.Context
import com.crow.module_book.R
import com.crow.mangax.R as mangaR
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading

/**
 * 单页翻页模式（横向 / 纵向）的列表装配。
 *
 * 过渡页的构造方式与 [DoublePageLoader] 保持一致：每段显式生成，不再"复制上一章的
 * 收尾过渡页再改 id"。旧写法里同一个 item 的章节 id 来自后一章、两侧文字来自不同章，
 * 往回翻会出现"上一话"指向下一章的情况；而且两侧的"没有相邻章"判断写成了
 * `if (prev == null)`——`mPrevMessage` / `mNextMessage` 是非空 String，条件恒假，
 * 于是"暂无下一话"与重试按钮永远不会出现。
 */
object PagerLoader {

    fun obtainPagerPages(
        context: Context,
        readerMappers: List<Pair<Int, ReaderContent>>,
        isReverse: Boolean
    ) : MutableList<Any> {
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

            if (index == 0) {
                // 第一段正文之前的过渡页：左半是上一话，右半是本章。
                // 右到左时两侧对调——文字在屏幕上的位置必须跟翻页方向一致。
                val prevMessage = if (prevUuid.isEmpty()) noPrevChapter else loading
                out.add(
                    if (isReverse) {
                        ReaderPageLoading(key, 1, info.mChapterName, prevMessage, currentUuid, prevUuid, currentUuid)
                    } else {
                        ReaderPageLoading(key, 1, prevMessage, info.mChapterName, prevUuid, currentUuid, currentUuid)
                    },
                )
            } else {
                // 两章之间只留一个过渡页：左半是前一章的章名，右半是本章的章名
                val prevName = readerMappers[index - 1].second.mChapterInfo.mChapterName
                val prevText = context.getString(R.string.book_prev_val, prevName)
                val nextText = context.getString(R.string.book_next_val, info.mChapterName)
                out.removeAt(out.size - 1)
                out.add(
                    if (isReverse) {
                        ReaderPageLoading(key, 1, nextText, prevText, currentUuid, prevUuid, currentUuid)
                    } else {
                        ReaderPageLoading(key, 1, prevText, nextText, prevUuid, currentUuid, currentUuid)
                    },
                )
            }

            out.addAll(value.mPages)

            // 本章之后的过渡页：左半是本章，右半是下一话（右到左同样对调）
            val thisText = context.getString(R.string.book_prev_val, info.mChapterName)
            val nextMessage = if (nextUuid.isEmpty()) noNextChapter else loading
            val pagePos = value.mPages.size.coerceAtLeast(1)
            out.add(
                if (isReverse) {
                    ReaderPageLoading(key, pagePos, nextMessage, thisText, nextUuid, currentUuid, currentUuid)
                } else {
                    ReaderPageLoading(key, pagePos, thisText, nextMessage, currentUuid, nextUuid, currentUuid)
                },
            )
        }
        return out
    }

    /**
     * 某一侧加载失败：把该侧文字清空，让界面显示重试按钮。
     *
     * 空字符串是"这一侧出错"的约定；相邻章的 uuid 仍然保留，重试才知道要请求哪一章。
     */
    fun obtainErrorPages(pages: MutableList<Any>, isNext: Boolean?, isReverse: Boolean): MutableList<Any>? {
        if (pages.isEmpty()) return null
        if (isNext == true) {
            val last = pages.last()
            if (last is ReaderPageLoading) {
                pages.removeAt(pages.size - 1)
                pages.add(if(isReverse) last.copy(mPrevMessage = "", mLoadNext = false) else last.copy(mNextMessage = "", mLoadNext = true))
            }
        } else {
            val first = pages.first()
            if (first is ReaderPageLoading) {
                pages.removeAt(0)
                pages.add(0, if(isReverse) first.copy(mNextMessage = "", mLoadNext = true) else first.copy(mPrevMessage = "", mLoadNext = false))
            }
        }
        return pages
    }

    fun obtainPagerPosition(chapterId: Int, pages: List<Pair<Int, ReaderContent>>, position: Int): Int {
        if (pages.size == 1) { return position }
        var total = 0
        pages.forEach {
            if (it.first == chapterId) { return total + position } else {
                total += 1
            }
            total += it.second.mPages.size
        }
        return 0
    }
}
