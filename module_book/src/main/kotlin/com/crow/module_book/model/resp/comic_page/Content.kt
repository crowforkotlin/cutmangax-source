package com.crow.module_book.model.resp.comic_page

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class Content(
    @Transient
    var mChapterID: Int = 0,
    @Transient
    var mChapterPagePos: Int = 0,
    @SerialName("url")
    val mImageUrl: String = "",
)
