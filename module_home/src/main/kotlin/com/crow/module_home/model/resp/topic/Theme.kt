package com.crow.module_home.model.resp.topic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Theme(

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String? = null
)