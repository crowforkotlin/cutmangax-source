package com.crow.module_book.model.resp.comic_browser

import com.squareup.moshi.Json


data class Browse(
    @Json(name =  "chapter_id")
    val chapterId: String? = null,
    @Json(name =  "chapter_name")
    val chapterName: String = "",
    @Json(name =  "chapter_uuid")
    val chapterUuid: String? = null,
    @Json(name =  "comic_id")
    val comicId: String? = null,
    @Json(name =  "comic_uuid")
    val comicUuid: String? = null,
    @Json(name =  "path_word")
    val pathWord: String? = null
)