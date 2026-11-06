package com.crow.module_main.model.resp.novel_history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Author (

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String? = null
)