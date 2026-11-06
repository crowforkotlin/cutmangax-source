package com.crow.module_mine.model.resp.user_info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class GenderX(

    @SerialName("display")
    val mDisplay: String = "",

    @SerialName("value")
    val mValue: Int? = 0
)