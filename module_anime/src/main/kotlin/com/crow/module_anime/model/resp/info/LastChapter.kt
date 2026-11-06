package com.crow.module_anime.model.resp.info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class LastChapter(

    @SerialName("name")
    val mName: String = "",

    @SerialName("uuid")
    val mUUID: String = "",
)