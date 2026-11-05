package com.crow.module_book.model.resp.novel_catelogue

import com.squareup.moshi.Json


data class Volume(
    @Json(name =  "book_id")
    val bookId: String? = null,
    @Json(name =  "book_path_word")
    val bookPathWord: String = "",
    @Json(name =  "contents")
    val contents: List<Content> = emptyList(),
    @Json(name =  "count")
    val count: Int = 0,
    @Json(name =  "id")
    val id: String? = null,
    @Json(name =  "index")
    val index: Int = 0,
    @Json(name =  "name")
    val name: String = "",
    @Json(name =  "next")
    val next: String? = null,
    @Json(name =  "prev")
    val prev: Any? = null,
    @Json(name =  "sort")
    val sort: Int = 0,
    @Json(name =  "txt_addr")
    val txtAddr: String? = null,
    @Json(name =  "txt_encoding")
    val txtEncoding: String? = null
)