package com.crow.module_mine.model.resp.user_info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Gender(

    @SerialName("key")
    val mKey: Int = 0,

    @SerialName("value")
    val mValue: String? = null
)