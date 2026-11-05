package com.crow.module_home.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_home.model.resp.topic.TopicResp

sealed class TopicIntent : BaseMviIntent() {
    data class GetTopic(val pathword: String = "", val topicResp: TopicResp? = null) : TopicIntent()
    data class GetTopicInfo(val pathword: String = "", val result: Map<String, Any>? = null) : TopicIntent()
}