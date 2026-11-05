package com.crow.module_main.model.resp.comic_history


import com.squareup.moshi.Json

data class ComicHistoryResp(

    @Json(name = "limit")
    val mLimit: Int = 0,

    @Json(name = "list")
    val mList: List<ComicHistoryResult> = emptyList(),

    @Json(name = "offset")
    val mOffset: Int = 0,

    @Json(name = "total")
    val mTotal: Int? = 0
)