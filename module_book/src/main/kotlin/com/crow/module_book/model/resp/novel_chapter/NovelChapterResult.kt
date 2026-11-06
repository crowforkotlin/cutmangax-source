package com.crow.module_book.model.resp.novel_chapter

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class NovelChapterResult (
    @SerialName("book_id")
    val bookId: String? = null,
    @SerialName("book_path_word")
    val bookPathWord: String = "",
    @SerialName("count")
    val count: Int = 0,
    @SerialName("id")
    val id: String? = null,
    @SerialName("index")
    val index: Int = 0,
    @SerialName("name")
    val name: String = "",
    @SerialName("next")
    val next: String = "",
    @SerialName("prev")
    val prev: String = "",
    @SerialName("sort")
    val sort: Int? = 0
)