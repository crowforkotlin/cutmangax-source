package com.crow.module_home.ui.viewmodel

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
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.module_home.model.intent.TopicIntent
import com.crow.module_home.model.resp.topic.TopicResult
import com.crow.module_home.network.HomeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import java.net.HttpURLConnection

class TopicViewModel(
    private val repository: HomeRepository,
) : BaseMviViewModel<TopicIntent>() {
    var mTopicFlowPage: Flow<PagingData<TopicResult>>? by mutableStateOf(null)

    /** 当前专题 pathword；Route 用它区分「同一专题从详情返回」与「进入新专题」 */
    var mTopicPathWord: String? = null

    /** 简介缓存：详情页返回时直接恢复显示，避免重新请求与重复转换 */
    var mTopicBrief: String by mutableStateOf("")
    var mTopicBriefLoaded: Boolean by mutableStateOf(false)

    override fun dispatcher(intent: TopicIntent) {
        when (intent) {
            is TopicIntent.GetTopicInfo -> onTopicInfo(intent)
            is TopicIntent.GetTopic -> error("Please use an overloaded function with a lambda")
        }
    }

    override fun dispatcher(
        intent: TopicIntent,
        onEndAction: () -> Unit,
    ) {
        when (intent) {
            is TopicIntent.GetTopic -> getTopic(intent)
            else -> {}
        }
        onEndAction()
    }

    private fun getTopic(intent: TopicIntent.GetTopic) {
        mTopicFlowPage =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 20,
                        initialLoadSize = 20,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<TopicResult>(AppMessage.TOPICS()) { position, pagesize ->
                        val result =
                            flowResult(
                                repository.getTopic(intent.pathword.orEmpty(), position, pagesize),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value)
                                intent.copy(topicResp = value.mResults)
                            }
                        OffsetPage(items = result.mResults.mList, total = result.mResults.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun onTopicInfo(intent: TopicIntent.GetTopicInfo) {
        flowResult(intent, repository.getTopicInfo(intent.pathword.orEmpty())) { value ->
            intent.copy(result = value.mResults)
        }
    }

    private fun requireEnvelopeOk(value: MangaXResultResp<*>?) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(AppMessage.TOPICS()))
        }
    }
}
