package com.crow.module_book.model.resp.comic_page

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Restrict(

    @SerialName("display")
    val display: String = "",

    @SerialName("value")
    val value: Int? = 0
)