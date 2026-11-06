package com.crow.module_book.model.resp.novel_info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class LastChapter(
    @SerialName("id")
    val mId: String? = null,

    @SerialName("name")
    val mName: String? = null
)