package com.crow.module_discover.model.resp.comic_home

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class DiscoverComicHomeResult (

    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("free_type")
    val mFreeType: FreeType? = null,

    @SerialName("males")
    val mMales: List<JsonElement> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("theme")
    val mTheme: List<Theme> = emptyList()
)