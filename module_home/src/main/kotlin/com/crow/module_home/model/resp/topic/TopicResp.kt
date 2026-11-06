package com.crow.module_home.model.resp.topic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class TopicResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<TopicResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)