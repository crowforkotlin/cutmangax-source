package com.crow.module_book.model.resp.comic_info

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicInfoResult(

    @SerialName("alias")
    val mAlias: String = "",

    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("b_404")
    val mB404: Boolean = false,

    @SerialName("b_hidden")
    val mBHidden: Boolean = false,

    @SerialName("brief")
    val mBrief: String = "",

    @SerialName("close_comment")
    val mBloseComment: Boolean = false,

    @SerialName("close_roast")
    val mCloseRoast: Boolean = false,

    @SerialName("clubs")
    val mClubs: List<JsonElement> = emptyList(),

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("free_type")
    val mFreeType: FreeType = FreeType(),

    @SerialName("img_type")
    val mImgType: Int = 0,

    @SerialName("last_chapter")
    val mLastChapter: LastChapter = LastChapter(),

    @SerialName("males")
    val mMales: List<JsonElement> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("parodies")
    val mParodies: List<JsonElement> = emptyList(),

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("reclass")
    val mReclass: Reclass = Reclass(),

    @SerialName("region")
    val mRegion: Region = Region(),

    @SerialName("restrict")
    val mRestrict: Restrict = Restrict(),

    @SerialName("seo_baidu")
    val mSeoBaidu: String = "",

    @SerialName("status")
    val mStatus: Status = Status(),

    @SerialName("theme")
    val mTheme: List<Theme> = emptyList(),

    @SerialName("uuid")
    val mUuid: String? = null,
)