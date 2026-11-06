package com.crow.module_main.model.resp.comic_history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicHistoryResult(

    @SerialName("comic")
    val mComic: Comic = Comic(),

    @SerialName("id")
    val mID: Int = 0,

    @SerialName("last_chapter_id")
    val mLastChapterId: String? = null,

    @SerialName("last_chapter_name")
    val mLastChapterName: String? = null
)