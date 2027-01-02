package com.crow.module_home.ui.viewmodel

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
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
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.ComicDatas
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import com.crow.module_home.model.resp.homepage.results.toRecommendationComic
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.network.HomeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.launch
import java.net.HttpURLConnection

class HomeViewModel(
    private val repository: HomeRepository,
    private val mHandle: SavedStateHandle,
) : BaseMviViewModel<HomeIntent>() {
    suspend fun searchUpdateTime(
        tab: Int,
        pathword: String,
    ): String? {
        val response =
            when (tab) {
                0 -> repository.getSearchComicUpdate(pathword).first()
                1 -> repository.getSearchNovelUpdate(pathword).first()
                else -> error("不支持的搜索类型")
            }
        if (response.mCode == 404) return null
        check(response.mCode == 200) { response.mMessage }
        return when (tab) {
            0 -> response.mResults?.comic?.updated
            else -> response.mResults?.book?.updated
        }
    }

    /**
     * 轮播图数据
     *
     * 2023-10-31 23:34:57 周二 下午
     * @author crowforkotlin
     */
    val mBanners: MutableState<List<Banner>> = mutableStateOf(listOf())
    val mTopics: MutableState<List<Topices>> = mutableStateOf(listOf())
    val mRecommend: MutableState<List<RecComicsResult>> = mutableStateOf(listOf())

    /** 首页是否已有可展示内容：复用内容策略，供路由统一读取 */
    val hasHomeContent: Boolean
        get() = HomeContentPolicy.hasContent(mBanners.value, mTopics.value, mRecommend.value)

    /** 是否正在取推荐：推荐页用它显示底部加载圈 */
    var mRecLoading by mutableStateOf(false)

    /** 首页是否正在加载：由 ViewModel 统一收口，仅 onCompletion 复位，观察者缺席时也不会一直转圈 */
    var mHomeRefreshing by mutableStateOf(false)
        private set

    /** 无缓存的首屏失败需要保留，供可见页面在新连接恢复时重试。 */
    var mHomeInitialFailed by mutableStateOf(false)
        private set

    private var lastHomeAttemptConnection: Long? = null

    fun retryHomeOnConnection(
        active: Boolean,
        connection: Long?,
    ) {
        if (connection != DownloadNetwork.activeConnection.value) return
        if (
            shouldRetryHomeOnConnection(
                active,
                hasHomeContent,
                mHomeRefreshing,
                mHomeInitialFailed,
                connection,
                lastHomeAttemptConnection,
            )
        ) {
            input(HomeIntent.GetHomePage())
        }
    }

    /** 推荐池是否到底：连续两批没有新增就置位，之后不再请求 */
    var mRecExhausted by mutableStateOf(false)

    /** 失败后暂停自动预取，直到用户明确重试。 */
    var mRecFailed by mutableStateOf(false)
        private set

    fun retryRecommendation() {
        if (mHomeRefreshing) return
        if (!canRetryRecommendation(mRecLoading, mRecFailed)) return
        mRecEmptyPages = 0
        mRecFailed = false
        input(HomeIntent.GetRecPageByRefresh())
    }

    /** 连续无新增的批次数 */
    private var mRecEmptyPages = 0

    private val recommendationPages = RecommendationPages()

    private val recommendationOwnership = RecommendationOwnership()

    /** 是否已切换到热门榜单真分页兜底 */
    private var mUsePopularFallback = false

    /** 榜单兜底的分页偏移 */
    private var mPopularOffset = 0

    fun saveScrollY(y: Int) {
        mHandle["scrollY"] = y
    }

    fun getScrollY(): Int? = mHandle.get<Int>("scrollY")

    /**
     * 刷新起始索引 默认 = 3
     *
     * 2023-10-31 23:35:09 周二 下午
     * @author crowforkotlin
     */
    private var mRefreshStartIndex = 3

    /**
     * 搜索分页流：每次搜索意图输入都会整体换掉，替换本身没有任何通知机制，
     * 所以调用方（[SearchRoute]）要用递增的搜索计数作 key 重新 collect。
     */
    var mComicSearchFlowPage: Flow<PagingData<SearchComicResult>>? = null
    var mNovelSearchFlowPage: Flow<PagingData<SearchNovelResult>>? = null

    /** 漫画搜索分页缓存子作用域：每次新查询替换并取消同标签旧缓存任务 */
    private val mComicPagingScope = PagingCacheScope(viewModelScope)

    /** 小说搜索分页缓存子作用域：与漫画标签各自独立，替换互不影响 */
    private val mNovelPagingScope = PagingCacheScope(viewModelScope)

    /** 获取主页 （返回数据量很多）*/
    private fun getHomePage(intent: HomeIntent.GetHomePage) {
        // 刷新中直接忽略重复请求，避免并发覆盖内容和分页游标
        if (mHomeRefreshing) return
        mHomeRefreshing = true
        mHomeInitialFailed = false
        lastHomeAttemptConnection = DownloadNetwork.activeConnection.value
        flowResult(
            intent,
            flow { emitAll(repository.getHomePage()) }
                .onEach { value ->
                    // 先校验业务码再校验内容；原始轮播交给策略按 mType 判定，避免重复过滤
                    if (value.mCode != HttpURLConnection.HTTP_OK) {
                        throw IllegalStateException(value.errorText())
                    }
                    val banners = value.mResults.mBanners
                    val topics =
                        value.mResults.mTopics
                            ?.mResult
                            .orEmpty()
                    val recommend =
                        value.mResults.mRecComicsResult
                            ?.mResult
                            .orEmpty()
                    if (!HomeContentPolicy.hasContent(banners, topics, recommend)) {
                        throw IllegalStateException(value.errorText())
                    }
                }.onEmpty {
                    throw IllegalStateException(AppMessage.EMPTY_RESPONSE())
                }.onCompletion { cause ->
                    if (cause != null && cause !is CancellationException && !hasHomeContent) {
                        mHomeInitialFailed = true
                    }
                    // 无论成功、失败还是取消都收回指示器，不依赖外部观察者
                    mHomeRefreshing = false
                },
        ) { value ->
            // 先撤销旧分页的写入权，避免取消期间的结束回调影响新首页。
            recommendationOwnership.invalidate()
            mRecLoading = false
            // 成功时整体替换，合法空栏目也清空，避免混入旧数据
            mBanners.value = HomeContentPolicy.filterBanners(value.mResults.mBanners)
            mTopics.value =
                HomeContentPolicy.filterTopics(
                    value.mResults.mTopics
                        ?.mResult
                        .orEmpty(),
                )
            val incoming =
                value.mResults.mRecComicsResult
                    ?.mResult
                    .orEmpty()
            recommendationPages.reset()
            val firstPage = recommendationPages.page(incoming, 0)
            mRecommend.value = firstPage.items
            mRefreshStartIndex = firstPage.nextOffset
            mRecEmptyPages = 0
            mRecExhausted = false
            mRecFailed = false
            mUsePopularFallback = false
            mPopularOffset = 0
            intent.copy(homePageData = value)
        }
    }

    private fun <T> loadRecommendationPage(
        intent: HomeIntent.GetRecPageByRefresh,
        source: () -> Flow<MangaXResultResp<T>>,
        onComplete: () -> Unit = {},
        map: (MangaXResultResp<T>) -> HomeIntent,
    ) {
        if (!canLoadRecommendation(mRecLoading, mRecExhausted, mRecFailed)) return
        mRecLoading = true
        val token = recommendationOwnership.begin()
        val job =
            viewModelScope.launch(start = CoroutineStart.LAZY) {
                var succeeded = false
                try {
                    // 在当前协程内收集，取消后基类不会继续发布旧请求状态。
                    val single =
                        flow { emit(source().first()) }.onEach { value ->
                            if (!recommendationOwnership.owns(token)) throw CancellationException("请求已替换")
                            check(value.mCode == HttpURLConnection.HTTP_OK)
                        }
                    collectRequest(intent, { single }) { value ->
                        if (!recommendationOwnership.owns(token)) throw CancellationException("请求已替换")
                        map(value).also { succeeded = true }
                    }
                    if (!succeeded) recommendationOwnership.ifOwned(token) { mRecFailed = true }
                } finally {
                    recommendationOwnership.finish(token) { mRecLoading = false }
                }
                if (succeeded) recommendationOwnership.ifOwned(token, onComplete)
            }
        recommendationOwnership.attach(token, job)
        job.start()
    }

    private fun getRecPageByRefresh(intent: HomeIntent.GetRecPageByRefresh) {
        if (mUsePopularFallback) {
            loadPopularFallback(intent)
            return
        }
        loadRecommendationPage(
            intent = intent,
            source = { repository.getRecPageByRefresh(REC_PAGE_SIZE, mRefreshStartIndex) },
            onComplete = {
                if (mUsePopularFallback) {
                    mRecEmptyPages = 0
                    loadPopularFallback(intent)
                } else if (mRecEmptyPages > 0) {
                    getRecPageByRefresh(intent)
                }
            },
        ) { value ->
            val incoming = value.mResults.mResult
            val page = recommendationPages.page(incoming, mRefreshStartIndex)
            if (page.items.isNotEmpty()) mRecommend.value = mRecommend.value + page.items
            mRefreshStartIndex = page.nextOffset
            if (page.items.isEmpty()) {
                mRecEmptyPages++
            } else {
                mRecEmptyPages = 0
            }
            // 推荐池见底或连续两批无新增时，无缝切换至热门榜单真分页兜底，避免滚到 12 条就死胡同
            if (incoming.isEmpty() || mRecEmptyPages >= 2) {
                mUsePopularFallback = true
            }
            intent.copy(recPageData = value)
        }
    }

    /** 推荐池耗尽后使用热门榜单继续分页。 */
    private fun loadPopularFallback(intent: HomeIntent.GetRecPageByRefresh) {
        loadRecommendationPage(
            intent = intent,
            source = { repository.getPopularComics(REC_PAGE_SIZE, mPopularOffset) },
            onComplete = {
                if (!mRecExhausted && !mRecFailed && mRecEmptyPages > 0) loadPopularFallback(intent)
            },
        ) { value ->
            val incoming = value.mResults.mResult
            val mapped =
                incoming.map { comic ->
                    RecComicsResult(
                        mType = 1,
                        mComic = comic.toRecommendationComic(),
                    )
                }
            val page = recommendationPages.page(mapped, mPopularOffset)
            if (page.items.isNotEmpty()) mRecommend.value = mRecommend.value + page.items
            mPopularOffset = page.nextOffset
            mRecEmptyPages = if (page.items.isEmpty()) mRecEmptyPages + 1 else 0
            val total = value.mResults.total ?: 0
            val complete =
                popularRecommendationsComplete(incoming.size, mPopularOffset, total, mRecEmptyPages, REC_PAGE_SIZE)
            if (complete) {
                mRecExhausted = true
            } else if (shouldPausePopularRecommendations(complete, mRecEmptyPages)) {
                mRecFailed = true
            }
            intent.copy(
                recPageData =
                    MangaXResultResp(
                        mCode = value.mCode,
                        mMessage = value.mMessage,
                        mResults =
                            ComicDatas(
                                mResult = mapped,
                                offset = value.mResults.offset,
                                mLimit = value.mResults.mLimit,
                                total = value.mResults.total,
                            ),
                    ),
            )
        }
    }

    private fun onSearchComic(intent: HomeIntent.SearchComic) {
        mComicSearchFlowPage =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 20,
                        initialLoadSize = 20,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<SearchComicResult>(AppMessage.COMIC_SEARCH()) { position, pagesize ->
                        // 限流走 HTTP 200 + code 210 信封，results 为空，不在这里拦下来
                        // UI 就会把「服务器拒绝」当成「查无结果」。其他非 200 同理：
                        // 把服务器的原话抛出去，分页源落到 LoadResult.Error 走重试。
                        var envelope: MangaXResultResp<*>? = null
                        val result =
                            flowResult(
                                repository.doSearchComic(intent.keyword.orEmpty(), intent.type.orEmpty(), position, pagesize),
                                intent,
                            ) { value ->
                                envelope = value
                                intent.copy(searchComicResp = value.mResults)
                            }
                        requireEnvelopeOk(envelope) { AppMessage.COMIC_SEARCH() }
                        OffsetPage(items = result.mResults.mList, total = result.mResults.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(mComicPagingScope.replace())
    }

    private fun onSearchNovel(intent: HomeIntent.SearchNovel) {
        mNovelSearchFlowPage =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 20,
                        initialLoadSize = 20,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<SearchNovelResult>(AppMessage.NOVEL_SEARCH()) { position, pagesize ->
                        // 同漫画搜索：非 200 信封抛服务器原话，避免错误被当成空结果
                        var envelope: MangaXResultResp<*>? = null
                        val result =
                            flowResult(
                                repository.doSearchNovel(intent.keyword.orEmpty(), intent.type.orEmpty(), position, pagesize),
                                intent,
                            ) { value ->
                                envelope = value
                                intent.copy(searchNovelResp = value.mResults)
                            }
                        requireEnvelopeOk(envelope) { AppMessage.NOVEL_SEARCH() }
                        OffsetPage(items = result.mResults.mList, total = result.mResults.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(mNovelPagingScope.replace())
    }

    /**
     * 非 200 业务码的响应信封直接抛错（消息取服务器原话），而不是把空 results 当正常返回。
     * 随后由 PagingSource 的 catch 落到 LoadResult.Error，UI 显示重试而非"查无结果"。
     */
    private fun <T> requireEnvelopeOk(
        value: MangaXResultResp<T>?,
        source: () -> String,
    ) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(source()))
        }
    }

    override fun dispatcher(intent: HomeIntent) {
        when (intent) {
            is HomeIntent.GetHomePage -> getHomePage(intent)
            is HomeIntent.GetRecPageByRefresh -> if (!mHomeRefreshing) getRecPageByRefresh(intent)
            is HomeIntent.SearchComic -> onSearchComic(intent)
            is HomeIntent.SearchNovel -> onSearchNovel(intent)
        }
    }
}

/** 推荐每次取的条数：首页横滑一屏左右，够预取下一屏 */
private const val REC_PAGE_SIZE = 30
