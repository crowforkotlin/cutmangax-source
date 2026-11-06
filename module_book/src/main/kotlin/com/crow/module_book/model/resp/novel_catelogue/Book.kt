package com.crow.module_book.model.resp.novel_catelogue

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Book(

    @SerialName("name")
    val name: String = "",

    @SerialName("path_word")
    val pathWord: String = "",

    @SerialName("uuid")
    val uuid: String? = null
)