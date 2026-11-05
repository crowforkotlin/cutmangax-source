package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.squareup.moshi.Json


data class NovelChapterResp(
    @Json(name =  "limit")
    val mLimit: Int = 0,

    @Json(name =  "list")
    val mList: List<NovelChapterResult> = emptyList(),

    @Json(name =  "offset")
    val mOffset: Int = 0,

    @Json(name =  "total")
    val mTotal: Int? = 0
)