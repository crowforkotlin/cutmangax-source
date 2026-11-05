package com.crow.module_book.model.resp.comic_comment_total


import com.squareup.moshi.Json

data class ComicTotalCommentResp(

    @Json(name = "limit")
    val mLimit: Int = 0,

    @Json(name = "list")
    val mList: List<ComicTotalCommentResult> = emptyList(),

    @Json(name = "offset")
    val mOffset: Int = 0,

    @Json(name = "total")
    val mTotal: Int? = 0
)