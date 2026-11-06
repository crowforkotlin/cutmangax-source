package com.crow.module_book.model.resp.novel_info

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class NovelInfoResult(
    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("brief")
    val mBrief: String = "",

    @SerialName("close_comment")
    val mCloseComment: Boolean = false,

    @SerialName("close_roast")
    val mCloseRoast: Boolean = false,

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",

    @SerialName("last_chapter")
    val mLastChapter: LastChapter = LastChapter(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("parodies")
    val mParodies: List<JsonElement> = emptyList(),

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("region")
    val mRegion: Region = Region(),

    @SerialName("status")
    val mStatus: Status = Status(),

    @SerialName("theme")
    val mTheme: List<Theme> = emptyList(),

    @SerialName("uuid")
    val mUuid: String? = null
)