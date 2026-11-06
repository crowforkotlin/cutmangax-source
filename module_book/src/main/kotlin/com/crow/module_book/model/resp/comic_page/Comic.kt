package com.crow.module_book.model.resp.comic_page

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Comic(

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("restrict")
    val mRestrict: Restrict? = null,

    @SerialName("uuid")
    val mUuid: String? = null
)