package com.crow.module_book.model.resp.comic_chapter

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicChapterResult(
    @SerialName("comic_id")
    val comicId: String? = null,

    @SerialName("comic_path_word")
    val comicPathWord: String = "",

    @SerialName("count")
    val count: Int = 0,

    @SerialName("datetime_created")
    val datetimeCreated: String? = null,

    @SerialName("group_id")
    val groupId: JsonElement? = null,

    @SerialName("group_path_word")
    val groupPathWord: String = "",

    @SerialName("img_type")
    val imgType: Int? = null,

    @SerialName("index")
    val index: Int = 0,

    @SerialName("name")
    val name: String = "",

    @SerialName("news")
    val news: String? = null,

    @SerialName("next")
    val next: String = "",

    @SerialName("ordered")
    val ordered: Int = 0,

    @SerialName("prev")
    val prev: String = "",

    @SerialName("size")
    val size: Int = 0,

    @SerialName("type")
    val type: Int = 0,

    @SerialName("uuid")
    val uuid: String? = null,
)