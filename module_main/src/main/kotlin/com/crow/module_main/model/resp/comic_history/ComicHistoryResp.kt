package com.crow.module_main.model.resp.comic_history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicHistoryResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<ComicHistoryResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)