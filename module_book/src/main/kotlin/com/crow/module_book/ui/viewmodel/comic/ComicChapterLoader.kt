package com.crow.module_book.ui.viewmodel.comic

import com.crow.mangax.model.MangaXStrings
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.model.entity.comic.reader.ReaderInfo
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.comic_page.Content

/**
 * ● ComicChapterLoader
 *
 * ● 2024/3/9 00:17
 * @author crowforkotlin
 * @formatter:on
 */
class ComicChapterLoader {
    companion object {
        const val MAX_PAGE_SIZE = 150
        const val MAX_CHAPTER_SIZE = 2
    }

    private var mIncrementPageID: Int = 0

    /**
     * 章节页面ID 对应 当前阅读器的内容
     *
     * 2024-01-15 23:46:34 周一 下午
     * @author crowforkotlin
     */
    val chapterPageList: MutableList<Pair<Int, ReaderContent>> = mutableListOf()
    val chapterPageMapper: HashMap<Int, ReaderContent> = hashMapOf()
    var mPageTotalSize = 0

    var mLoadPrevUuid: String? = null
    var mLoadNextUuid: String? = null

    fun clear() {
        chapterPageList.clear()
        chapterPageMapper.clear()
        mPageTotalSize = 0
        mLoadPrevUuid = null
        mLoadNextUuid = null
    }

    /**
     * 获取ReaderContent、根据条件决定是否删除缓存
     *
     * 2024-03-09 01:19:59 周六 上午
     * @author crowforkotlin
     */
    fun obtainReaderContent(
        isNext: Boolean?,
        page: ComicPageResp,
    ): ReaderContent {
        val chapterUuid = page.mChapter.mUuid.orEmpty()
        // 并发预加载或失败重试返回同一章时直接复用已有项，避免列表重复插入同一话
        chapterPageList.firstOrNull { it.second.mChapterInfo.mChapterUuid == chapterUuid }?.let {
            return it.second
        }
        return with(page) {
            val pages = createChapterPages()
            val info =
                ReaderInfo(
                    mChapterIndex = mChapter.mIndex,
                    mChapterUuid = chapterUuid,
                    mChapterName = mChapter.mName.orEmpty(),
                    mChapterCount = mChapter.mCount,
                    mChapterUpdate = mChapter.mDatetimeCreated.orEmpty(),
                    mPrevUUID = mChapter.mPrev,
                    mNextUUID = mChapter.mNext,
                )
            val reader =
                ReaderContent(
                    mComicName = mComic.mName.orEmpty(),
                    mComicUuid = mComic.mUuid.orEmpty(),
                    mComicPathword = mComic.mPathWord.orEmpty(),
                    mPages = pages,
                    mChapterInfo = info,
                )
            mPageTotalSize += pages.size
            if (chapterPageList.size > MAX_CHAPTER_SIZE && mPageTotalSize > MAX_PAGE_SIZE) {
                chapterPageList.tryDeleteCache(isNext)
            }
            if (chapterPageList.size == 0) {
                mLoadNextUuid = info.mNextUUID
                mLoadPrevUuid = info.mPrevUUID
            }
            if (isNext == true) {
                chapterPageList.add(mIncrementPageID to reader)
                mLoadNextUuid = info.mNextUUID
            } else {
                chapterPageList.add(0, mIncrementPageID to reader)
                mLoadPrevUuid = info.mPrevUUID
            }
            chapterPageMapper[mIncrementPageID] = reader
            mIncrementPageID++
            reader
        }
    }

    /**
     * 尝试删除ChapterPageMapper缓存
     *
     * 2024-03-09 01:17:16 周六 上午
     * @author crowforkotlin
     */
    private fun MutableList<Pair<Int, ReaderContent>>.tryDeleteCache(isNext: Boolean?) {
        val prev = first()
        val next = last()
        if (isNext == true) {
            mPageTotalSize -= prev.second.mPages.size
            removeAt(0)
            chapterPageMapper.remove(prev.first)
            mLoadPrevUuid = first().second.mChapterInfo.mPrevUUID
        } else {
            mPageTotalSize -= next.second.mPages.size
            removeAt(size - 1)
            chapterPageMapper.remove(next.first)
            mLoadNextUuid = last().second.mChapterInfo.mNextUUID
        }
    }

    private fun ComicPageResp.createChapterPages(): List<Content> {
        if (mChapter.mContents.isEmpty()) {
            mChapter.mWords = mutableListOf(0)
            mChapter.mContents = mutableListOf(Content(mImageUrl = MangaXStrings.Repository.IMAGE_ERROR))
        }
        // `words` 是"这张图排第几"的索引表，只在服务端需要重排时下发。当前的
        // `/chapter/{uuid}` 响应完全不带该字段，此时 `words.zip(contents)` 得到空列表，
        // 阅读器会把一整章渲染成占位图。缺字段按自然顺序补 0..n-1：`contents` 本身
        // 就是顺序的，补出来的序表与"不排序"等价，而带 `words` 的旧响应仍走重排。
        if (mChapter.mWords.size != mChapter.mContents.size) {
            mChapter.mWords = MutableList(mChapter.mContents.size) { it }
        }
        val pages: List<Content> =
            mChapter.mWords
                .zip(mChapter.mContents)
                .sortedBy { it.first }
                .mapIndexed { index, pair ->
                    val content = pair.second
                    content.mChapterPagePos = index
                    content.mChapterID = mIncrementPageID
                    content
                }.also { mChapter.mContents = it.toMutableList() }
                .toList()
        return pages
    }
}
