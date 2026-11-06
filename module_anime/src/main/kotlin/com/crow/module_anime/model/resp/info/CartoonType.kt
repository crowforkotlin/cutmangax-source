package com.crow.module_anime.model.resp.info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class CartoonType(

    @SerialName("display")
    val mDisplay: String = "",

    @SerialName("value")
    val mValue: Int = 0,
)