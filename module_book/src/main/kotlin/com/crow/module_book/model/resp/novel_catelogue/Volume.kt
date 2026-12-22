package com.crow.module_book.model.resp.novel_catelogue

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class Volume(
    @SerialName("book_id")
    val bookId: String? = null,
    @SerialName("book_path_word")
    val bookPathWord: String = "",
    @SerialName("contents")
    val contents: List<Content> = emptyList(),
    @SerialName("count")
    val count: Int = 0,
    @SerialName("id")
    val id: String? = null,
    @SerialName("index")
    val index: Int = 0,
    @SerialName("name")
    val name: String = "",
    @SerialName("next")
    val next: String? = null,
    @SerialName("prev")
    val prev: JsonElement? = null,
    @SerialName("sort")
    val sort: Int = 0,
    @SerialName("txt_addr")
    val txtAddr: String? = null,
    @SerialName("txt_encoding")
    val txtEncoding: String? = null,
)
