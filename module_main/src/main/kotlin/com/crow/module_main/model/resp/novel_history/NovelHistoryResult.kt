package com.crow.module_main.model.resp.novel_history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class NovelHistoryResult(

    @SerialName("book")
    val mBook: Book = Book(),

    @SerialName("last_chapter_id")
    val mLastChapterId: String? = null,

    @SerialName("last_chapter_name")
    val mLastChapterName: String? = null
)