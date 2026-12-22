package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ComicCommentResp(
    @SerialName("detail")
    val mDetail: String? = null,
)
