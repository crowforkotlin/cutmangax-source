package com.crow.module_main.model.resp.novel_history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class NovelHistoryResp(
    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<NovelHistoryResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)