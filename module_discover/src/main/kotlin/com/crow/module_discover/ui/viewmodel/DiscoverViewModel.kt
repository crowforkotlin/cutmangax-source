package com.crow.module_discover.ui.viewmodel

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.tools.extensions.log
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.DiscoverComicTagResp
import com.crow.module_discover.model.resp.DiscoverNovelHomeResp
import com.crow.module_discover.model.resp.DiscoverNovelTagResp
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.crow.module_discover.model.source.DiscoverComicHomeDataSource
import com.crow.module_discover.model.source.DiscoverNovelHomeDataSource
import com.crow.module_discover.network.DiscoverRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_discovery/src/main/kotlin/com/crow/module_discovery
 * @Time: 2023/3/9 13:24
 * @Author: CrowForKotlin
 * @Description: DiscoveryViewModel
 * @formatter:on
 **************************/
class DiscoverViewModel(val repository: DiscoverRepository) : BaseMviViewModel<DiscoverIntent>() {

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

    // 排序方式
    private var mOrder: String = "-datetime_updated"
    private var mTheme: String = ""
    private var mRegion: String = ""

    // 轻小说的类别与漫画分开存：同一个 VM 同时给两个标签页用，
    // 共用一份 theme 会让「漫画选了类别，切到轻小说也带着那个条件」
    private var mNovelTheme: String = ""

    fun setOrder(order: String) {
        mOrder = order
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
                .onSuccess { value -> mNovelTagResp = value.mResults }
                .onFailure { error -> mNovelTagError = error.message?.take(80) }
        }
    }

    private fun getComicHome(intent: DiscoverIntent.GetComicHome) {
        mDiscoverComicHomeFlowPager = Pager(
            config = PagingConfig(
                pageSize = 30,
                initialLoadSize = 30,
                enablePlaceholders = true
            ),
            pagingSourceFactory = {
                DiscoverComicHomeDataSource { position, pageSize ->
                    flowResult(
                        repository.getComicHome(
                            position,
                            pageSize,
                            order = mOrder,
                            theme = mTheme,
                            region = mRegion,
                        ), intent
                    ) { value ->
                        if (mTotals == 0) mTotals = value.mResults.mTotal.orZero()
                        intent.copy(comicHomeResp = value.mResults)
                    }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    /** 当前分类页的 key（类型|类别|排序）：Route 用它判断返回时是否真的需要重建分页流 */
    var mCategoryKey: String? = null

    /** 分类结果页的分页流：与浏览页分开，互不影响筛选与滚动位置 */
    var mCategoryFlowPager: Flow<PagingData<DiscoverComicHomeResult>>? by mutableStateOf(null)

    private fun getCategoryComic(intent: DiscoverIntent.GetCategoryComic) {
        mCategoryKey = "c|${intent.theme}|${intent.ordering}|${intent.region}"
        mCategoryFlowPager = Pager(
            config = PagingConfig(pageSize = 30, initialLoadSize = 30, enablePlaceholders = true),
            pagingSourceFactory = {
                DiscoverComicHomeDataSource { position, pageSize ->
                    flowResult(
                        repository.getComicHome(position, pageSize, intent.ordering, intent.theme, intent.region),
                        intent,
                    ) { value -> intent.copy(pageResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }
    /** 小说分类结果页的分页流 */
    var mCategoryNovelFlowPager: Flow<PagingData<DiscoverNovelHomeResult>>? by mutableStateOf(null)

    private fun getCategoryNovel(intent: DiscoverIntent.GetCategoryNovel) {
        mCategoryKey = "n|${intent.theme}|${intent.ordering}|"
        mCategoryNovelFlowPager = Pager(
            config = PagingConfig(pageSize = 30, initialLoadSize = 30, enablePlaceholders = true),
            pagingSourceFactory = {
                DiscoverNovelHomeDataSource { position, pageSize ->
                    flowResult(
                        repository.getNovelHome(position, pageSize, intent.ordering, intent.theme),
                        intent,
                    ) { value -> intent.copy(pageResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }
    private fun getNovelHome(intent: DiscoverIntent.GetNovelHome) {
        mDiscoverNovelHomeFlowPager = Pager(
            config = PagingConfig(
                pageSize = 30,
                initialLoadSize = 30,
                enablePlaceholders = true
            ),
            pagingSourceFactory = {
                DiscoverNovelHomeDataSource { position, pageSize ->
                    mNovelHomeData = flowResult(
                        repository.getNovelHome(position, pageSize, mOrder, mNovelTheme),
                        intent
                    ) { value ->
                        intent.copy(novelHomeResp = value.mResults)
                    }.mResults
                    mNovelHomeData
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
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
