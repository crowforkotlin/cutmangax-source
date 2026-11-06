package com.crow.module_anime.model.resp.discover

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class DiscoverPageResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<DiscoverPageResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int = 0,
)