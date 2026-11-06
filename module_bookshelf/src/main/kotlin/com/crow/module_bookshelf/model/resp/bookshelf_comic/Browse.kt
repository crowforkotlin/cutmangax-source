package com.crow.module_bookshelf.model.resp.bookshelf_comic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Browse(
    @SerialName("chapter_name")
    val mChapterName: String = "",

    @SerialName("chapter_uuid")
    val mChapterUuid: String? = null,

    @SerialName("comic_uuid")
    val mComicUuid: String? = null,

    @SerialName("path_word")
    val mPathWord: String? = null
)