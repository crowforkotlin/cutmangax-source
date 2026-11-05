package com.crow.module_book.model.resp.comic_chapter

import com.squareup.moshi.Json


data class ComicChapterResult(
    @Json(name =  "comic_id")
    val comicId: String? = null,

    @Json(name =  "comic_path_word")
    val comicPathWord: String = "",

    @Json(name =  "count")
    val count: Int = 0,

    @Json(name =  "datetime_created")
    val datetimeCreated: String? = null,

    @Json(name =  "group_id")
    val groupId: Any? = null,

    @Json(name =  "group_path_word")
    val groupPathWord: String = "",

    @Json(name =  "img_type")
    val imgType: Int? = null,

    @Json(name =  "index")
    val index: Int = 0,

    @Json(name =  "name")
    val name: String = "",

    @Json(name =  "news")
    val news: String? = null,

    @Json(name =  "next")
    val next: String = "",

    @Json(name =  "ordered")
    val ordered: Int = 0,

    @Json(name =  "prev")
    val prev: String = "",

    @Json(name =  "size")
    val size: Int = 0,

    @Json(name =  "type")
    val type: Int = 0,

    @Json(name =  "uuid")
    val uuid: String? = null,
)