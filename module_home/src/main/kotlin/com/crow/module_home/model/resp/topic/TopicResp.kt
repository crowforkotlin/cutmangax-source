package com.crow.module_home.model.resp.topic


import com.squareup.moshi.Json

data class TopicResp(

    @Json(name = "limit")
    val mLimit: Int = 0,

    @Json(name = "list")
    val mList: List<TopicResult> = emptyList(),

    @Json(name = "offset")
    val mOffset: Int = 0,

    @Json(name = "total")
    val mTotal: Int? = 0
)