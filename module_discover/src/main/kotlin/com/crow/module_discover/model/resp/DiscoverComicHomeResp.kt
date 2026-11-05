package com.crow.module_discover.model.resp

import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.squareup.moshi.Json


data class DiscoverComicHomeResp(

    @Json(name =  "limit")
    val mLimit: Int = 0,

    @Json(name =  "list")
    val mList: List<DiscoverComicHomeResult> = emptyList(),

    @Json(name =  "offset")
    val mOffset: Int = 0,

    @Json(name =  "total")
    val mTotal: Int? = 0
)