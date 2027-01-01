package com.crow.module_discover.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.crow.base.application.AppMessage
import com.crow.base.application.networkHint
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.DiscoverComicTagResp
import com.crow.module_discover.model.resp.DiscoverNovelTagResp
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.crow.module_discover.network.DiscoverRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DiscoverViewModel(
    val repository: DiscoverRepository,
) : BaseMviViewModel<DiscoverIntent>() {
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

    private val comicHomeCache = PagingCacheScope(viewModelScope)
    private val novelHomeCache = PagingCacheScope(viewModelScope)
    private val comicCategoryCache = PagingCacheScope(viewModelScope)
    private val novelCategoryCache = PagingCacheScope(viewModelScope)

    private var comicQuery = DiscoverQuery("-datetime_updated", "")
    private var novelQuery = DiscoverQuery("-datetime_updated", "")

    fun setComicOrder(order: String) {
        comicQuery = comicQuery.copy(order = order)
    }

    fun setNovelOrder(order: String) {
        novelQuery = novelQuery.copy(order = order)
    }

    fun setTheme(theme: String) {
        comicQuery = comicQuery.copy(theme = theme)
    }

    fun setNovelTheme(theme: String) {
        novelQuery = novelQuery.copy(theme = theme)
    }

    fun setRegion(region: String) {
        comicQuery = comicQuery.copy(region = region)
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

    private fun getComicHome() {
        val query = comicQuery
        mDiscoverComicHomeFlowPager =
            discoverPager(comicHomeCache, AppMessage.COMIC_LIST(), { position, size ->
                repository.getComicHome(position, size, query.order, query.theme, query.region)
            }) { page -> OffsetPage(page.mList, page.mTotal) }
    }

    var mCategoryKey: String? = null
    var mCategoryFlowPager: Flow<PagingData<DiscoverComicHomeResult>>? by mutableStateOf(null)
    var mCategoryNovelFlowPager: Flow<PagingData<DiscoverNovelHomeResult>>? by mutableStateOf(null)

    private fun getCategoryComic(intent: DiscoverIntent.GetCategoryComic) {
        mCategoryKey = "c|${intent.theme}|${intent.ordering}|${intent.region}"
        mCategoryFlowPager =
            discoverPager(comicCategoryCache, AppMessage.COMIC_CATEGORIES(), { position, size ->
                repository.getComicHome(position, size, intent.ordering, intent.theme, intent.region)
            }) { page -> OffsetPage(page.mList, page.mTotal) }
    }

    private fun getCategoryNovel(intent: DiscoverIntent.GetCategoryNovel) {
        mCategoryKey = "n|${intent.theme}|${intent.ordering}|"
        mCategoryNovelFlowPager =
            discoverPager(novelCategoryCache, AppMessage.NOVEL_CATEGORIES(), { position, size ->
                repository.getNovelHome(position, size, intent.ordering, intent.theme)
            }) { page -> OffsetPage(page.mList, page.mTotal) }
    }

    private fun getNovelHome() {
        val query = novelQuery
        mDiscoverNovelHomeFlowPager =
            discoverPager(novelHomeCache, AppMessage.NOVEL_LIST(), { position, size ->
                repository.getNovelHome(position, size, query.order, query.theme)
            }) { page -> OffsetPage(page.mList, page.mTotal) }
    }

    override fun dispatcher(intent: DiscoverIntent) {
        when (intent) {
            is DiscoverIntent.GetComicTag -> getComicTag(intent)
            is DiscoverIntent.GetComicHome -> getComicHome()
            is DiscoverIntent.GetNovelTag -> getNovelTag(intent)
            is DiscoverIntent.GetNovelHome -> getNovelHome()
            is DiscoverIntent.GetCategoryComic -> getCategoryComic(intent)
            is DiscoverIntent.GetCategoryNovel -> getCategoryNovel(intent)
        }
    }
}
