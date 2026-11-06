package com.crow.module_anime.model.resp.info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Category(

    @SerialName("display")
    val mDisplay: String = "",

    @SerialName("value")
    val mValue: Int = 0,
)