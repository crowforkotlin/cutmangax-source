package com.crow.module_anime.model.resp.video

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Line1(

    @SerialName("config")
    val mConfig: Boolean = false,

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",
)