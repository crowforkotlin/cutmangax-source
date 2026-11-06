package com.crow.module_book.model.resp.comic_comment_total

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicTotalCommentResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<ComicTotalCommentResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)