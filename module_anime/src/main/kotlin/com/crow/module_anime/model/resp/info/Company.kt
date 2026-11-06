package com.crow.module_anime.model.resp.info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Company(

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",
)