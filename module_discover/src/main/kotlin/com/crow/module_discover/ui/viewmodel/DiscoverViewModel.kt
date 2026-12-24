package com.crow.module_discover.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.application.networkHint
import com.crow.base.tools.extensions.log
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.DiscoverComicTagResp
import com.crow.module_discover.model.resp.DiscoverNovelHomeResp
import com.crow.module_discover.model.resp.DiscoverNovelTagResp
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.crow.module_discover.network.DiscoverRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.net.HttpURLConnection

class DiscoverViewModel(
    val repository: DiscoverRepository,
) : BaseMviViewModel<DiscoverIntent>() {
    var mCurrentItem: Int = 0

    // 暴露的 发现漫画主页流
    var mDiscoverComicHomeFlowPager: Flow<PagingData<DiscoverComicHomeResult>>? by mutableStateOf(null)
        private set

    // 暴露的 发现轻小说主页流
    var mDiscoverNovelHomeFlowPager: Flow<PagingData<DiscoverNovelHomeResult>>? by mutableStateOf(null)
        private set

    // 漫画标签数据
    var mComicTagResp: DiscoverComicTagResp? by mutableStateOf(null)

    // 轻小说标签数据
    var mNovelTagResp: DiscoverNovelTagResp? by mutableStateOf(null)

    /** 类别接口失败时的提示文案（空表示没出错） */
    var mNovelTagError: String? by mutableStateOf(null)

    var mNovelHomeData: DiscoverNovelHomeResp? = null
        private set

    var mTotals: Int = 0
        private set

    // 漫画与轻小说的排序分开存：同一个 VM 给两个标签页用，共用会让一边切排序污染另一边
    private var mComicOrder: String = "-datetime_updated"
    private var mNovelOrder: String = "-datetime_updated"
    private var mTheme: String = ""
    private var mRegion: String = ""

    // 轻小说的类别与漫画分开存：同一个 VM 同时给两个标签页用，
    // 共用一份 theme 会让「漫画选了类别，切到轻小说也带着那个条件」
    private var mNovelTheme: String = ""

    fun setComicOrder(order: String) {
        mComicOrder = order
    }

    fun setNovelOrder(order: String) {
        mNovelOrder = order
    }

    fun setTheme(theme: String) {
        mTheme = theme
    }

    fun setNovelTheme(theme: String) {
        mNovelTheme = theme
    }

    fun setRegion(region: String) {
        mRegion = region
    }

    private fun getComicTag(intent: DiscoverIntent.GetComicTag) {
        flowResult(intent, repository.getComicTag()) { value ->
            mComicTagResp = value.mResults
            intent.copy(comicTagResp = value.mResults, type = intent.type)
        }
    }

    private fun getNovelTag(intent: DiscoverIntent.GetNovelTag) {
        // 手动发请求而不是走 flowResult：这条接口的失败原因（曾经是缺请求头导致 SSL 失败）
        // 需要能落到界面提示上，而 flowResult 的异常分支不便于在这里定制文案
        viewModelScope.launch {
            runCatching { repository.getNovelTag().first() }
                .onSuccess { value ->
                    mNovelTagError = null
                    mNovelTagResp = value.mResults
                }.onFailure { error -> mNovelTagError = error.networkHint() ?: AppMessage.LOAD_FAILED() }
        }
    }

    private fun getComicHome(intent: DiscoverIntent.GetComicHome) {
        mDiscoverComicHomeFlowPager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 30,
                        initialLoadSize = 30,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<DiscoverComicHomeResult>(AppMessage.COMIC_LIST()) { position, pageSize ->
                        val result =
                            flowResult(
                                repository.getComicHome(
                                    position,
                                    pageSize,
                                    order = mComicOrder,
                                    theme = mTheme,
                                    region = mRegion,
                                ),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.COMIC_LIST())
                                mTotals = value.mResults.mTotal.orZero()
                                intent.copy(comicHomeResp = value.mResults)
                            }
                        val page = result.mResults
                        OffsetPage(items = page.mList, total = page.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    /** 当前分类页的 key（类型|类别|排序）：Route 用它判断返回时是否真的需要重建分页流 */
    var mCategoryKey: String? = null

    /** 分类结果页的分页流：与浏览页分开，互不影响筛选与滚动位置 */
    var mCategoryFlowPager: Flow<PagingData<DiscoverComicHomeResult>>? by mutableStateOf(null)

    private fun getCategoryComic(intent: DiscoverIntent.GetCategoryComic) {
        mCategoryKey = "c|${intent.theme}|${intent.ordering}|${intent.region}"
        mCategoryFlowPager =
            Pager(
                config = PagingConfig(pageSize = 30, initialLoadSize = 30, enablePlaceholders = true),
                pagingSourceFactory = {
                    OffsetPagingSource<DiscoverComicHomeResult>(AppMessage.COMIC_CATEGORIES()) { position, pageSize ->
                        val result =
                            flowResult(
                                repository.getComicHome(position, pageSize, intent.ordering, intent.theme, intent.region),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.COMIC_CATEGORIES())
                                mTotals = value.mResults.mTotal.orZero()
                                intent.copy(pageResp = value.mResults)
                            }
                        val page = result.mResults
                        OffsetPage(items = page.mList, total = page.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    /** 小说分类结果页的分页流 */
    var mCategoryNovelFlowPager: Flow<PagingData<DiscoverNovelHomeResult>>? by mutableStateOf(null)

    private fun getCategoryNovel(intent: DiscoverIntent.GetCategoryNovel) {
        mCategoryKey = "n|${intent.theme}|${intent.ordering}|"
        mCategoryNovelFlowPager =
            Pager(
                config = PagingConfig(pageSize = 30, initialLoadSize = 30, enablePlaceholders = true),
                pagingSourceFactory = {
                    OffsetPagingSource<DiscoverNovelHomeResult>(AppMessage.NOVEL_CATEGORIES()) { position, pageSize ->
                        val result =
                            flowResult(
                                repository.getNovelHome(position, pageSize, intent.ordering, intent.theme),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.NOVEL_CATEGORIES())
                                mTotals = value.mResults.mTotal.orZero()
                                intent.copy(pageResp = value.mResults)
                            }
                        val page = result.mResults
                        OffsetPage(items = page.mList, total = page.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun getNovelHome(intent: DiscoverIntent.GetNovelHome) {
        mDiscoverNovelHomeFlowPager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 30,
                        initialLoadSize = 30,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<DiscoverNovelHomeResult>(AppMessage.NOVEL_LIST()) { position, pageSize ->
                        val result =
                            flowResult(
                                repository.getNovelHome(position, pageSize, mNovelOrder, mNovelTheme),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.NOVEL_LIST())
                                mTotals = value.mResults.mTotal.orZero()
                                mNovelHomeData = value.mResults
                                intent.copy(novelHomeResp = value.mResults)
                            }
                        val page = result.mResults
                        OffsetPage(items = page.mList, total = page.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun requireEnvelopeOk(
        value: MangaXResultResp<*>?,
        source: String,
    ) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(source))
        }
    }

    override fun dispatcher(intent: DiscoverIntent) {
        when (intent) {
            is DiscoverIntent.GetComicTag -> getComicTag(intent)
            is DiscoverIntent.GetComicHome -> getComicHome(intent)
            is DiscoverIntent.GetNovelTag -> getNovelTag(intent)
            is DiscoverIntent.GetNovelHome -> getNovelHome(intent)
            is DiscoverIntent.GetCategoryComic -> getCategoryComic(intent)
            is DiscoverIntent.GetCategoryNovel -> getCategoryNovel(intent)
        }
    }
}

/** Treats a missing Int as 0 so paging arithmetic keeps compiling. */
internal fun Int?.orZero(): Int = this ?: 0
