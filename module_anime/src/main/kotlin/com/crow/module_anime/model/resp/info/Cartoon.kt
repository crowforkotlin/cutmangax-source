package com.crow.module_anime.model.resp.info

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Cartoon(
    @SerialName("b_subtitle")
    val mBSubtitle: Boolean = false,

    @SerialName("brief")
    val mBrief: String = "",

    @SerialName("cartoon_type")
    val mCartoonType: CartoonType = CartoonType(),

    @SerialName("category")
    val mCategory: Category = Category(),

    @SerialName("company")
    val mCompany: Company = Company(),

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String? = null,

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("free_type")
    val mFreeType: FreeType = FreeType(),

    @SerialName("grade")
    val mGrade: Grade = Grade(),

    @SerialName("last_chapter")
    val mLastChapter: LastChapter = LastChapter(),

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
    val mTheme: List<Theme> = emptyList(),

    @SerialName("uuid")
    val mUUID: String = "",

    @SerialName("years")
    val mYears: String = "",
)