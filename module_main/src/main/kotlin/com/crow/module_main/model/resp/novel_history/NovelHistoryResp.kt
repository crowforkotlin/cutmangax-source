package com.crow.module_main.model.resp.novel_history


import com.squareup.moshi.Json

data class NovelHistoryResp(
    @Json(name = "limit")
    val mLimit: Int = 0,

    @Json(name = "list")
    val mList: List<NovelHistoryResult> = emptyList(),

    @Json(name = "offset")
    val mOffset: Int = 0,

    @Json(name = "total")
    val mTotal: Int? = 0
)