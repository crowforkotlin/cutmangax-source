package com.crow.module_anime.model.resp.site

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class SiteResp(

    @SerialName("api")
    val mApi: List<List<String>>,

    @SerialName("image")
    val mImage: String = "",

    @SerialName("share")
    val mShare: List<String>,

    @SerialName("static")
    val mStatic: String = "",
)