package com.crow.module_home.ui.viewmodel

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.model.source.ComicSearchDataSource
import com.crow.module_home.model.source.NovelSearchDataSource
import com.crow.module_home.network.HomeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_home/src/main/kotlin/com/crow/module_home/view
 * @Time: 2023/3/6 0:11
 * @Author: CrowForKotlin
 * @Description: HomeViewModel
 * @formatter:on
 **************************/
class HomeViewModel(private val repository: HomeRepository, private val mHandle: SavedStateHandle) : BaseMviViewModel<HomeIntent>() {

    /**
     * 轮播图数据
     *
     * 2023-10-31 23:34:57 周二 下午
     * @author crowforkotlin
     */
    val mBanners: MutableState<List<Banner>> = mutableStateOf(listOf())
    val mTopics: MutableState<List<Topices>> = mutableStateOf(listOf())
    val mRecommend: MutableState<List<RecComicsResult>> = mutableStateOf(listOf())

    fun saveScrollY(y: Int) {
        mHandle["scrollY"] = y
    }
    fun getScrollY(): Int? {
        return mHandle.get<Int>("scrollY")
    }

    /**
     * 刷新起始索引 默认 = 3
     *
     * 2023-10-31 23:35:09 周二 下午
     * @author crowforkotlin
     */
    private var mRefreshStartIndex = 3

    var mComicSearchFlowPage : Flow<PagingData<SearchComicResult>>? = null
    var mNovelSearchFlowPage : Flow<PagingData<SearchNovelResult>>? = null
    var mSearching: Boolean = false

    /** 获取主页 （返回数据量很多）*/
    private fun getHomePage(intent: HomeIntent.GetHomePage) {
        flowResult(intent, repository.getHomePage()) { value ->
            mBanners.value = value.mResults.mBanners.filter { banner: Banner -> banner.mType <= 2 }
            mTopics.value = value.mResults.mTopics?.mResult.orEmpty()
            mRecommend.value = value.mResults.mRecComicsResult?.mResult.orEmpty()
            intent.copy(homePageData = value)
        }
    }

    // 通过刷新的方式 获取推荐
    private fun getRecPageByRefresh(intent: HomeIntent.GetRecPageByRefresh) {
        flowResult(intent, repository.getRecPageByRefresh(3, mRefreshStartIndex)) { value ->
            mRecommend.value = value.mResults.mResult
            mRefreshStartIndex += 3
            intent.copy(recPageData = value)
        }
    }

    private fun onSearchComic(intent: HomeIntent.SearchComic) {
        mComicSearchFlowPage = Pager(
            config = PagingConfig(
                pageSize = 20,
                initialLoadSize = 20,
                enablePlaceholders = true,
            ),
            pagingSourceFactory = {
                ComicSearchDataSource { position, pagesize ->
                    flowResult(repository.doSearchComic(intent.keyword.orEmpty(), intent.type.orEmpty(), position, pagesize), intent) { value -> intent.copy(searchComicResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun onSearchNovel(intent: HomeIntent.SearchNovel) {
        mNovelSearchFlowPage = Pager(
            config = PagingConfig(
                pageSize = 20,
                initialLoadSize = 20,
                enablePlaceholders = true,
            ),
            pagingSourceFactory = {
                NovelSearchDataSource { position, pagesize ->
                    flowResult(repository.doSearchNovel(intent.keyword.orEmpty(), intent.type.orEmpty(), position, pagesize), intent) { value -> intent.copy(searchNovelResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    override fun dispatcher(intent: HomeIntent) {
        when (intent) {
            is HomeIntent.GetHomePage -> getHomePage(intent)
            is HomeIntent.GetRecPageByRefresh -> getRecPageByRefresh(intent)
            is HomeIntent.SearchComic -> onSearchComic(intent)
            is HomeIntent.SearchNovel -> onSearchNovel(intent)
        }
    }
}