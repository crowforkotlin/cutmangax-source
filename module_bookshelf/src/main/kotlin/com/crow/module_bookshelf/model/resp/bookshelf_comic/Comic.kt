package com.crow.module_bookshelf.model.resp.bookshelf_comic

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_bookshelf.model.resp.bookshelf.Author

@Serializable
data class Comic(
    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("b_display")
    val mBDisplay: Boolean = false,

    @SerialName("browse")
    val mBrowse: Browse? = null,

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("last_chapter_id")
    val mLastChapterId: String? = null,

    @SerialName("last_chapter_name")
    val mLastChapterName: String = "",

    @SerialName("males")
    val mMales: List<JsonElement> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("status")
    val mStatus: Int = 0,

    @SerialName("theme")
    val mTheme: List<JsonElement> = emptyList(),

    @SerialName("uuid")
    val mUuid: String? = null
)