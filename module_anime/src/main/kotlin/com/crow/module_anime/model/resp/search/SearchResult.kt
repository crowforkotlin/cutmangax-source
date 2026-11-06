package com.crow.module_anime.model.resp.search

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class SearchResult(

    @SerialName("alias")
    val mAlias: String? = null,

    @SerialName("company")
    val mCompany: Company = Company(),

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("males")
    val mMales: List<JsonElement> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("parodies")
    val mParodies: JsonElement? = null,

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("theme")
    val mTheme: List<JsonElement> = emptyList(),

    @SerialName("years")
    val mYears: String = "",
)