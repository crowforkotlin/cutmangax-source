package com.crow.module_mine.model.resp.user_info

import com.squareup.moshi.Json


data class Gender(

    @Json(name =  "key")
    val mKey: Int = 0,

    @Json(name =  "value")
    val mValue: String? = null
)