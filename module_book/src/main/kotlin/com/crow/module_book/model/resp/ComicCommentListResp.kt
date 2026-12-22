package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ComicCommentListResp(
    @SerialName("limit")
    val mLimit: Int = 0,
    @SerialName("list")
    val mList: List<ComicCommentListResult> = emptyList(),
    @SerialName("offset")
    val mOffset: Int = 0,
    @SerialName("total")
    val mTotal: Int? = 0,
)
