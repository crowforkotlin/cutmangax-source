package com.crow.module_home.model.resp.search.novel_result

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Author(

    @SerialName("alias")
    val mAlias: String = "",

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String? = null
)