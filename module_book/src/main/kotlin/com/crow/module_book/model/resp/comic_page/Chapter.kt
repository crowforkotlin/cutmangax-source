package com.crow.module_book.model.resp.comic_page

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Chapter(
    @SerialName("comic_id")
    val mComicId: String? = null,

    @SerialName("comic_path_word")
    val mComicPathWord: String = "",

    @SerialName("contents")
    var mContents: MutableList<Content> = mutableListOf(),

    @SerialName("count")
    val mCount: Int = 0,

    @SerialName("datetime_created")
    val mDatetimeCreated: String? = null,

    @SerialName("group_id")
    val mGroupId: JsonElement? = null,

    @SerialName("group_path_word")
    val mGroupPathWord: String = "",

    @SerialName("img_type")
    val mImageType: Int? = null,

    @SerialName("index")
    val mIndex: Int = 0,

    @SerialName("is_long")
    val mIsLong: Boolean = false,

    @SerialName("name")
    val mName: String = "",

    @SerialName("news")
    val mNews: String = "",

    @SerialName("next")
    val mNext: String = "",

    @SerialName("ordered")
    val mOrdered: Int = 0,

    @SerialName("prev")
    val mPrev: String = "",

    @SerialName("size")
    val mSize: Int = 0,

    @SerialName("type")
    val mType: Int = 0,

    @SerialName("uuid")
    val mUuid: String? = null,

    @SerialName("words")
    var mWords: MutableList<Int> = mutableListOf()
)

internal fun Chapter.getSortedContets() = mWords.zip(mContents).sortedBy { it.first }.map { it.second }.toMutableList()