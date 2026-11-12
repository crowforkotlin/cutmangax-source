package com.crow.module_home.ui.viewmodel

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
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
import com.crow.module_home.model.intent.TopicIntent
import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.model.resp.topic.TopicResult
import com.crow.module_home.model.source.ComicSearchDataSource
import com.crow.module_home.model.source.NovelSearchDataSource
import com.crow.module_home.model.source.TopicDataSource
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
class TopicViewModel(private val repository: HomeRepository) : BaseMviViewModel<TopicIntent>() {

    var mTopicFlowPage:Flow<PagingData<TopicResult>> ? by mutableStateOf(null)

    override fun dispatcher(intent: TopicIntent) {
        when (intent) {
            is TopicIntent.GetTopicInfo -> onTopicInfo(intent)
            is TopicIntent.GetTopic -> error("Please use an overloaded function with a lambda")
        }
    }

    override fun dispatcher(intent: TopicIntent, onEndAction: () -> Unit) {
        when(intent) {
            is TopicIntent.GetTopic -> getTopic(intent)
            else -> {}
        }
        onEndAction()
    }

    private fun getTopic(intent: TopicIntent.GetTopic) {
        mTopicFlowPage = Pager(
            config = PagingConfig(
                pageSize = 20,
                initialLoadSize = 20,
                enablePlaceholders = true,
            ),
            pagingSourceFactory = {
                TopicDataSource { position, pagesize ->
                    flowResult(repository.getTopic(intent.pathword.orEmpty(),  position, pagesize), intent) { value -> intent.copy(topicResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun onTopicInfo(intent: TopicIntent.GetTopicInfo) {
        flowResult(intent, repository.getTopicInfo(intent.pathword.orEmpty())) { value ->
            intent.copy(result = value.mResults)
        }
    }
}