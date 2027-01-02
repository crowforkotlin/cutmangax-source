package com.crow.module_discover.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.crow.base.application.AppMessage
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.crow.module_discover.network.DiscoverRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class DiscoverViewModel(
    val repository: DiscoverRepository,
) : BaseMviViewModel<DiscoverIntent>() {
    // 暴露的 发现漫画主页流
    var mDiscoverComicHomeFlowPager: Flow<PagingData<DiscoverComicHomeResult>>? by mutableStateOf(null)
        private set

    // 暴露的 发现轻小说主页流
    var mDiscoverNovelHomeFlowPager: Flow<PagingData<DiscoverNovelHomeResult>>? by mutableStateOf(null)
        private set

    private val comicTags =
        TagLoader(viewModelScope) {
            val result = repository.getComicTag().first()
            check(result.mCode == 200)
            result.mResults.takeIf { it.theme.orEmpty().isNotEmpty() || it.top.orEmpty().isNotEmpty() }
        }
    private val novelTags =
        TagLoader(viewModelScope) {
            val result = repository.getNovelTag().first()
            check(result.mCode == 200)
            result.mResults.takeIf { it.mTheme.isNotEmpty() }
        }

    val mComicTagResp get() = comicTags.state.value
    val mNovelTagResp get() = novelTags.state.value
    val comicTagsFailed get() = comicTags.state.status == TagStatus.Failed
    val novelTagsFailed get() = novelTags.state.status == TagStatus.Failed

    fun loadComicTags(retry: Boolean = false) = comicTags.load(retry)

    fun loadNovelTags(retry: Boolean = false) = novelTags.load(retry)

    private val comicHomeCache = PagingCacheScope(viewModelScope)
    private val novelHomeCache = PagingCacheScope(viewModelScope)
    private val comicCategoryCache = PagingCacheScope(viewModelScope)
    private val novelCategoryCache = PagingCacheScope(viewModelScope)

    private var comicQuery = DiscoverQuery("-datetime_updated", "")
    private var novelQuery = DiscoverQuery("-datetime_updated", "")

    internal val currentComicQuery get() = comicQuery
    internal val currentNovelQuery get() = novelQuery

    internal fun syncComicQuery(query: DiscoverQuery) {
        if (comicQuery == query && mDiscoverComicHomeFlowPager != null) return
        comicQuery = query
        input(DiscoverIntent.GetComicHome())
    }

    internal fun syncNovelQuery(query: DiscoverQuery) {
        if (novelQuery == query && mDiscoverNovelHomeFlowPager != null) return
        novelQuery = query
        input(DiscoverIntent.GetNovelHome())
    }

    private fun getComicHome() {
        val query = comicQuery
        mDiscoverComicHomeFlowPager =
            discoverPager(comicHomeCache, AppMessage.COMIC_LIST(), { position, size ->
                repository.getComicHome(position, size, query.order, query.theme, query.region)
            }) { page -> OffsetPage(page.mList, page.mTotal) }
    }

    var mCategoryKey: CategoryFilter? = null
    var mCategoryFlowPager: Flow<PagingData<DiscoverComicHomeResult>>? by mutableStateOf(null)
    var mCategoryNovelFlowPager: Flow<PagingData<DiscoverNovelHomeResult>>? by mutableStateOf(null)

    private fun getCategoryComic(intent: DiscoverIntent.GetCategoryComic) {
        mCategoryKey =
            CategoryFilter(false, intent.theme, intent.ordering, intent.region, intent.author?.takeIf { it.isNotBlank() }.orEmpty())
        mCategoryFlowPager =
            discoverPager(
                cache = comicCategoryCache,
                label = AppMessage.COMIC_CATEGORIES(),
                initialOffset = intent.initialOffset,
                source = { position, size ->
                    repository.getComicHome(position, size, intent.ordering, intent.theme, intent.region, intent.author)
                },
            ) { page -> OffsetPage(page.mList, page.mTotal) }
    }

    private fun getCategoryNovel(intent: DiscoverIntent.GetCategoryNovel) {
        mCategoryKey = CategoryFilter(true, intent.theme, intent.ordering, author = intent.author?.takeIf { it.isNotBlank() }.orEmpty())
        mCategoryNovelFlowPager =
            discoverPager(
                cache = novelCategoryCache,
                label = AppMessage.NOVEL_CATEGORIES(),
                initialOffset = intent.initialOffset,
                source = { position, size ->
                    repository.getNovelHome(position, size, intent.ordering, intent.theme, intent.author)
                },
            ) { page -> OffsetPage(page.mList, page.mTotal) }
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
            is DiscoverIntent.GetComicHome -> getComicHome()
            is DiscoverIntent.GetNovelHome -> getNovelHome()
            is DiscoverIntent.GetCategoryComic -> getCategoryComic(intent)
            is DiscoverIntent.GetCategoryNovel -> getCategoryNovel(intent)
        }
    }
}
