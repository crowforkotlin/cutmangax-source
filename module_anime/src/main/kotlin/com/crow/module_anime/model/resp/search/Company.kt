package com.crow.module_anime.model.resp.search

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Company(

    @SerialName("alias")
    val mAlias: String? = null,

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",
)