package com.crow.module_book.model.resp.comic_info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class LastChapter(

    @SerialName("name") val mName: String? = null,

    @SerialName("uuid") val mUuid: String? = null,
)