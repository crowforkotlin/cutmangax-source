package com.crow.module_main.model.resp.comic_history


import com.squareup.moshi.Json

data class ComicHistoryResult(

    @Json(name = "comic")
    val mComic: Comic = Comic(),

    @Json(name = "id")
    val mID: Int = 0,

    @Json(name = "last_chapter_id")
    val mLastChapterId: String? = null,

    @Json(name = "last_chapter_name")
    val mLastChapterName: String? = null
)