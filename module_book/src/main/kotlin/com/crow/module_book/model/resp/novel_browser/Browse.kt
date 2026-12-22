package com.crow.module_book.model.resp.novel_browser

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Browse(
    @SerialName("book_id")
    val bookId: String? = null,
    @SerialName("chapter_id")
    val chapterId: String? = null,
    @SerialName("chapter_name")
    val chapterName: String = "",
    @SerialName("path_word")
    val pathWord: String? = null,
)
