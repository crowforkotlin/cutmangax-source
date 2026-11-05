package com.crow.module_book.model.resp.novel_chapter

import com.squareup.moshi.Json


data class NovelChapterResult (
    @Json(name =  "book_id")
    val bookId: String? = null,
    @Json(name =  "book_path_word")
    val bookPathWord: String = "",
    @Json(name =  "count")
    val count: Int = 0,
    @Json(name =  "id")
    val id: String? = null,
    @Json(name =  "index")
    val index: Int = 0,
    @Json(name =  "name")
    val name: String = "",
    @Json(name =  "next")
    val next: String = "",
    @Json(name =  "prev")
    val prev: String = "",
    @Json(name =  "sort")
    val sort: Int? = 0
)