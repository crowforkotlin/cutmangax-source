package com.crow.module_bookshelf.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.mangax.ui.compose.card.workNames
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.network.BookShelfRepository
import com.crow.module_bookshelf.ui.compose.BookshelfAnnotationsController
import com.crow.module_bookshelf.ui.compose.BookshelfGroupController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.HttpURLConnection

class BookshelfViewModel(
    private val repository: BookShelfRepository,
) : ViewModel() {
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

    private val comicCache = PagingCacheScope(viewModelScope)
    private val novelCache = PagingCacheScope(viewModelScope)
    internal var pages by mutableStateOf<BookshelfPages?>(null)
        private set

    fun ensureLoaded(
        isLoggedIn: Boolean,
        readingAccount: String,
        order: String,
    ) {
        groupController.switchAccount(readingAccount.takeIf { isLoggedIn })
        if (!isLoggedIn) {
            comicCache.clear()
            novelCache.clear()
            pages = null
            clearLocalReadNames()
            return
        }
        if (pages?.account == readingAccount) return
        clearLocalReadNames()
        observeReadNames(readingAccount)
        pages = BookshelfPages(readingAccount, comicPager(order), novelPager(order))
    }

    private fun comicPager(initialOrder: String): BookshelfPager {
        val label = AppMessage.COMIC_SHELF()
        return createBookshelfPager(comicCache.replace(), label, initialOrder) { position, limit, order ->
            val result = repository.getBookshelfComic(position, limit, order).first()
            requireEnvelopeOk(result, label)
            val page = result.mResults
            val beans =
                page.mList.mapNotNull { item ->
                    val comic = item.mComic ?: return@mapNotNull null
                    MangaAdapterBean(
                        sourceOrder = order,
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
    }

    private fun novelPager(initialOrder: String): BookshelfPager {
        val label = AppMessage.NOVEL_SHELF()
        return createBookshelfPager(novelCache.replace(), label, initialOrder) { position, limit, order ->
            val result = repository.getBookshelfNovel(position, limit, order).first()
            requireEnvelopeOk(result, label)
            val page = result.mResults
            val beans =
                page.mList.mapNotNull { item ->
                    val novel = item.mNovel ?: return@mapNotNull null
                    MangaAdapterBean(
                        sourceOrder = order,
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
    }

    private fun requireEnvelopeOk(
        value: MangaXResultResp<*>?,
        source: String,
    ) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(source))
        }
    }
}

internal class BookshelfPages(
    val account: String,
    val comic: BookshelfPager,
    val novel: BookshelfPager,
)

internal data class BookshelfRequest(
    val order: String,
    val offset: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun createBookshelfPager(
    scope: CoroutineScope,
    label: String,
    initialOrder: String,
    initialOffset: Int = 0,
    fetch: suspend (Int, Int, String) -> OffsetPage<MangaAdapterBean>,
): BookshelfPager {
    val requests = MutableStateFlow(BookshelfRequest(initialOrder, initialOffset))
    // 同一账号保留一个展示流，新排序首屏到达前仍可阅读旧快照。
    val flow =
        requests
            .flatMapLatest { request ->
                Pager(
                    config = PagingConfig(pageSize = 20, initialLoadSize = 20, enablePlaceholders = true),
                    initialKey = request.offset,
                    pagingSourceFactory = {
                        OffsetPagingSource(label) { offset, limit ->
                            val page = fetch(offset, limit, request.order)
                            checkShelfPage(offset, page.items.size, page.rawCount, page.total, label)
                            page
                        }
                    },
                ).flow
            }.flowOn(Dispatchers.IO)
            .cachedIn(scope)
    return BookshelfPager(flow, requests)
}

// 回到书架时会重建组合树，重连次数应随分页缓存保留，避免重复请求同一次失败。
internal class BookshelfPager(
    val flow: Flow<PagingData<MangaAdapterBean>>,
    private val requests: MutableStateFlow<BookshelfRequest>,
    private var lastConnection: Long = DownloadNetwork.activeConnection.value ?: 0L,
) {
    private var userRefresh = false
    private var feedbackPending = false

    /** 只在源顺序确实需要更换时切换分页，返回值用于避免再触发一次 refresh。 */
    fun requestOrder(
        order: String,
        offset: Int,
        reuseOrder: String? = null,
    ): Boolean {
        val current = requests.value.order
        if (current == order || current == reuseOrder) return false
        requests.value = BookshelfRequest(order, offset.coerceAtLeast(0))
        return true
    }

    fun startUserRefresh(connection: Long?) {
        if (connection != null) lastConnection = maxOf(lastConnection, connection)
        userRefresh = true
        feedbackPending = true
    }

    fun takeRefreshFailure(): Boolean {
        if (!feedbackPending) return false
        feedbackPending = false
        return true
    }

    fun shouldRetry(
        connection: Long?,
        refresh: LoadState,
        hasItems: Boolean,
    ): Boolean {
        if (refresh is LoadState.NotLoading) {
            userRefresh = false
            feedbackPending = false
        }
        if (connection == null || connection <= lastConnection || refresh is LoadState.Loading) return false
        lastConnection = connection
        // 有缓存时只补用户主动刷新遇到的网络错误，避免切网重复请求业务失败的书架。
        return refresh is LoadState.Error && (!hasItems || (userRefresh && refresh.error is IOException))
    }
}

// 首屏回包与总数矛盾时保留重试入口。越界时仍交给分页源补最后一屏。
internal fun checkShelfPage(
    offset: Int,
    count: Int,
    rawCount: Int,
    total: Int?,
    source: String,
) {
    check(count > 0 || (rawCount == 0 && (total == null || total in 0..offset))) { AppMessage.PAGE_EMPTY(source) }
}
