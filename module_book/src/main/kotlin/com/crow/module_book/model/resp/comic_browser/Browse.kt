package com.crow.module_book.model.resp.comic_browser

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Browse(
    @SerialName("chapter_id")
    val chapterId: String? = null,
    @SerialName("chapter_name")
    val chapterName: String = "",
    @SerialName("chapter_uuid")
    val chapterUuid: String? = null,
    @SerialName("comic_id")
    val comicId: String? = null,
    @SerialName("comic_uuid")
    val comicUuid: String? = null,
    @SerialName("path_word")
    val pathWord: String? = null,
)
