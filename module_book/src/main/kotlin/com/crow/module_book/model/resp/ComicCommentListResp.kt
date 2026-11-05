package com.crow.module_book.model.resp


import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult
import com.squareup.moshi.Json

data class ComicCommentListResp(
    @Json(name = "limit")
    val mLimit: Int = 0,

    @Json(name = "list")
    val mList: List<ComicCommentListResult> = emptyList(),

    @Json(name = "offset")
    val mOffset: Int = 0,

    @Json(name = "total")
    val mTotal: Int? = 0
)