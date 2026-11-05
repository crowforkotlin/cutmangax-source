package com.crow.module_main.model.resp.update

import com.squareup.moshi.Json


data class Url(

    @Json(name =  "url_link")
    val mLink: String? = null,

    @Json(name =  "url_name")
    val mName: String = "",

    @Json(name = "url_online")
    val mOnline: Boolean = false,
)