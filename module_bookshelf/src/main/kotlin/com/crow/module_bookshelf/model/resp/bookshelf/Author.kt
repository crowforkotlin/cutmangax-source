package com.crow.module_bookshelf.model.resp.bookshelf

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Author(

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String? = null
)