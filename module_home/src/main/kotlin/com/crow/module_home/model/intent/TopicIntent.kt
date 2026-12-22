package com.crow.module_home.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_home.model.resp.topic.TopicResp
import kotlinx.serialization.json.JsonElement

sealed class TopicIntent : BaseMviIntent() {
    data class GetTopic(
        val pathword: String = "",
        val topicResp: TopicResp? = null,
    ) : TopicIntent()

    /**
     * 专题详情。
     *
     * 服务端 `results` 是字段不固定的对象（页面只取 `brief`），用 [JsonElement] 承接；
     * 换成 `Map<String, Any>` 会让 kotlinx.serialization 找不到 `Any` 的序列化器，
     * 进入专题页时直接抛 IllegalArgumentException。
     */
    data class GetTopicInfo(
        val pathword: String = "",
        val result: JsonElement? = null,
    ) : TopicIntent()
}
