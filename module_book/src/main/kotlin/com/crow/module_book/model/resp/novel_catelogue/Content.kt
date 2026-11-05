package com.crow.module_book.model.resp.novel_catelogue

import com.squareup.moshi.Json


data class Content(
    @Json(name =  "content")
    val content: String = "",
    @Json(name =  "content_type")
    val contentType: Int = 0,
    @Json(name =  "end_lines")
    val endLines: Int = 0,
    @Json(name =  "name")
    val name: String = "",
    @Json(name =  "start_lines")
    val startLines: Int? = 0
)