package com.crow.module_bookshelf.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mUpdatePrefix
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.mangax.ui.compose.card.workNames
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.model.intent.BookshelfIntent
import com.crow.module_bookshelf.network.BookShelfRepository
import com.crow.module_bookshelf.ui.compose.BookshelfAnnotationsController
import com.crow.module_bookshelf.ui.compose.BookshelfGroupController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.net.HttpURLConnection

class BookshelfViewModel(
    val repository: BookShelfRepository,
) : BaseMviViewModel<BookshelfIntent>() {
    internal val groupController = BookshelfGroupController(viewModelScope)
    internal val annotationsController = BookshelfAnnotationsController(viewModelScope)

    private var readJob: kotlinx.coroutines.Job? = null
    var mLocalReadNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    private fun clearLocalReadNames() {
        readJob?.cancel()
        mLocalReadNames = emptyMap()
    }

    private fun observeReadNames(account: String) {
        readJob =
            viewModelScope.launch {
                appMangaXDatabase.mChapterDao
                    .observeReadNames(account)
                    .map { rows -> rows.associate { "${it.book_type}:${it.book_uuid}" to it.chapter_name } }
                    .flowOn(Dispatchers.IO)
                    .collect { mLocalReadNames = it }
            }
    }

    var mComicFlowPager: Flow<PagingData<MangaAdapterBean>>? by mutableStateOf(null)
        private set
    var mNovelFlowPager: Flow<PagingData<MangaAdapterBean>>? by mutableStateOf(null)
        private set
    var mComicTotal: Int = 0
        private set
    var mNovelTotal: Int = 0
        private set

    private var mOrder = if (mUpdatePrefix) "-datetime_updated" else "-datetime_modifier"
    private var mLoadedLoggedIn: Boolean? = null
    private var mLoadedAccount: String? = null
    private var mLoadedOrder: String? = null

    private val comicCache = PagingCacheScope(viewModelScope)
    private val novelCache = PagingCacheScope(viewModelScope)

    fun getBookshelfComic(intent: BookshelfIntent.GetComic) {
        val order = mOrder
        mComicFlowPager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 20,
                        initialLoadSize = 20,
                        enablePlaceholders = true,
                    ),
                initialKey = intent.initialOffset,
                pagingSourceFactory = {
                    OffsetPagingSource<MangaAdapterBean>(AppMessage.COMIC_SHELF()) { position, pagesize ->
                        val result =
                            flowResult(repository.getBookshelfComic(position, pagesize, order), intent) { value ->
                                requireEnvelopeOk(value, AppMessage.COMIC_SHELF())
                                mComicTotal = value.mResults.mTotal.orZero()
                                intent.copy(bookshelfComicResp = value.mResults)
                            }
                        val page = result.mResults
                        val beans =
                            page.mList.mapNotNull { item ->
                                val comic = item.mComic ?: return@mapNotNull null
                                MangaAdapterBean(
                                    mUuid = comic.mUuid.orEmpty(),
                                    mName = comic.mName.orEmpty(),
                                    mCover = comic.mCover,
                                    mDatetimeUpdated = comic.mDatetimeUpdated,
                                    mLastBrowerName = item.mLastBrowse?.mLastBrowseName.orEmpty(),
                                    mLastChapterName = comic.mLastChapterName.orEmpty(),
                                    mPathword = comic.mPathWord.orEmpty(),
                                    mIsComic = true,
                                    author = workNames(comic.mAuthor) { it.mName },
                                )
                            }
                        // 过滤掉空项后 items 会比原始条数少，偏移推进必须按服务端原始条数
                        OffsetPage(items = beans, total = page.mTotal, rawCount = page.mList.size)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(comicCache.replace())
    }

    fun getBookshelfNovel(intent: BookshelfIntent.GetNovel) {
        val order = mOrder
        mNovelFlowPager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 20,
                        initialLoadSize = 20,
                        enablePlaceholders = true,
                    ),
                initialKey = intent.initialOffset,
                pagingSourceFactory = {
                    OffsetPagingSource<MangaAdapterBean>(AppMessage.NOVEL_SHELF()) { position, pagesize ->
                        val result =
                            flowResult(repository.getBookshelfNovel(position, pagesize, order), intent) { value ->
                                requireEnvelopeOk(value, AppMessage.NOVEL_SHELF())
                                mNovelTotal = value.mResults.mTotal.orZero()
                                intent.copy(bookshelfNovelResp = value.mResults)
                            }
                        val page = result.mResults
                        val beans =
                            page.mList.mapNotNull { item ->
                                val novel = item.mNovel ?: return@mapNotNull null
                                MangaAdapterBean(
                                    mUuid = novel.mUuid.orEmpty(),
                                    mName = novel.mName.orEmpty(),
                                    mCover = novel.mCover,
                                    mDatetimeUpdated = novel.mDatetimeUpdated,
                                    mLastBrowerName = item.mLastBrowse?.mLastBrowseName.orEmpty(),
                                    mLastChapterName = novel.mLastChapterName.orEmpty(),
                                    mPathword = novel.mPathWord.orEmpty(),
                                    mIsComic = false,
                                    author = workNames(novel.mAuthor) { it.mName },
                                )
                            }
                        OffsetPage(items = beans, total = page.mTotal, rawCount = page.mList.size)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(novelCache.replace())
    }

    /** 只有登录态、账号或排序真正变化，或分页流尚未建立时才重建；详情返回复用已有流。 */
    fun ensureLoaded(
        isLoggedIn: Boolean,
        readingAccount: String,
        order: String,
        comicOffset: Int,
        novelOffset: Int,
    ) {
        groupController.switchAccount(readingAccount.takeIf { isLoggedIn })
        if (!isLoggedIn) {
            comicCache.clear()
            novelCache.clear()
            mComicFlowPager = null
            mNovelFlowPager = null
            mComicTotal = 0
            mNovelTotal = 0
            mLoadedLoggedIn = false
            mLoadedAccount = readingAccount
            mLoadedOrder = null
            clearLocalReadNames()
            return
        }
        val contextChanged = mLoadedLoggedIn != true || mLoadedAccount != readingAccount
        if (contextChanged) {
            clearLocalReadNames()
            observeReadNames(readingAccount)
            mComicTotal = 0
            mNovelTotal = 0
            mComicFlowPager = null
            mNovelFlowPager = null
            mLoadedOrder = null
        }
        mLoadedLoggedIn = true
        mLoadedAccount = readingAccount
        val needLoad =
            contextChanged || mLoadedOrder != order || mOrder != order ||
                mComicFlowPager == null || mNovelFlowPager == null
        if (!needLoad) return
        mOrder = order
        mLoadedOrder = order
        input(BookshelfIntent.GetComic(initialOffset = if (contextChanged) 0 else comicOffset))
        input(BookshelfIntent.GetNovel(initialOffset = if (contextChanged) 0 else novelOffset))
    }

    /** 显式刷新 / 重试两类书架：同时重建漫画与轻小说分页流，避免只刷新漫画或漏掉另一类。 */
    fun reloadBookshelf(order: String) {
        mOrder = order
        mLoadedOrder = order
        input(BookshelfIntent.GetComic())
        input(BookshelfIntent.GetNovel())
    }

    private fun requireEnvelopeOk(
        value: MangaXResultResp<*>?,
        source: String,
    ) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(source))
        }
    }

    override fun dispatcher(intent: BookshelfIntent) {
        when (intent) {
            is BookshelfIntent.GetComic -> getBookshelfComic(intent)
            is BookshelfIntent.GetNovel -> getBookshelfNovel(intent)
        }
    }
}

/** Treats a missing Int as 0 so paging arithmetic keeps compiling. */
internal fun Int?.orZero(): Int = this ?: 0
