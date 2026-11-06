package com.crow.module_anime.model.resp.discover

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class DiscoverPageResult(

    @SerialName("b_subtitle")
    val mBSubtitle: Boolean = false,

    @SerialName("count")
    val mCount: Int = 0,

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String? = null,

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("males")
    val mMales: List<JsonElement> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("theme")
    val mTheme: List<JsonElement> = emptyList(),

    @SerialName("years")
    val mYears: String = "",
)