package com.crow.module_main.model.resp


import com.squareup.moshi.Json

data class MainHeaderResp(

    @Json(name = "append_key")
    val mAppendKey: Map<String, String> = emptyMap(),

    @Json(name = "remove_key")
    val mRemoveKey: List<String> = emptyList()
)