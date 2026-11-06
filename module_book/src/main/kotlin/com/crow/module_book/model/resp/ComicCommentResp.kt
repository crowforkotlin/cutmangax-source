package com.crow.module_book.model.resp


import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult

@Serializable
data class ComicCommentResp(
    @SerialName("detail")
    val mDetail: String? = null,
)