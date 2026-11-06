package com.crow.module_book.model.resp.comic_info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Region(

    @SerialName("display")
    val mDisplay: String = "",

    @SerialName("value")
    val mValue: Int? = 0
)