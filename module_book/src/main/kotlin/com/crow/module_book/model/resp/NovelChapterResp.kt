package com.crow.module_book.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult


@Serializable
data class NovelChapterResp(
    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<NovelChapterResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)