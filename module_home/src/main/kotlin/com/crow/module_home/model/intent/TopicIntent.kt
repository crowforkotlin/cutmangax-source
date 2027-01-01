package com.crow.module_home.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_home.model.resp.topic.TopicResp

sealed class TopicIntent : BaseMviIntent() {
    data class GetTopic(
        val pathword: String = "",
        val topicResp: TopicResp? = null,
    ) : TopicIntent()

    /**
     * 专题详情。
     *
     * [brief] 是校验后的简介文本：空字符串是有效结果，用于清空旧简介；
     * null 表示本次未取得有效简介，不能覆盖已有内容。
     */
    data class GetTopicInfo(
        val pathword: String = "",
        val brief: String? = null,
        val requestId: Any? = null,
    ) : TopicIntent()
}
