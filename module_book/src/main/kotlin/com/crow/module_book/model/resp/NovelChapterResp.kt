package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NovelChapterResp(
    @SerialName("limit")
    val mLimit: Int = 0,
    @SerialName("list")
    val mList: List<NovelChapterResult> = emptyList(),
    @SerialName("offset")
    val mOffset: Int = 0,
    @SerialName("total")
    val mTotal: Int? = 0,
)
