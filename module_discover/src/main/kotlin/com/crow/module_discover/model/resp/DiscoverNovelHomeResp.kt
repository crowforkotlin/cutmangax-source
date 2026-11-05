package com.crow.module_discover.model.resp

import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.squareup.moshi.Json


data class DiscoverNovelHomeResp(
    @Json(name =  "limit")
    val mLimit: Int = 0,

    @Json(name =  "list")
    val mList: List<DiscoverNovelHomeResult> = emptyList(),

    @Json(name =  "offset")
    val mOffset: Int = 0,

    @Json(name =  "total")
    val mTotal: Int? = 0
)