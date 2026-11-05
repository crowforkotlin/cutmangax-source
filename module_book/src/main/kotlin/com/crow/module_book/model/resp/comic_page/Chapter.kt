package com.crow.module_book.model.resp.comic_page

import com.squareup.moshi.Json


data class Chapter(
    @Json(name =  "comic_id")
    val mComicId: String? = null,

    @Json(name =  "comic_path_word")
    val mComicPathWord: String = "",

    @Json(name =  "contents")
    var mContents: MutableList<Content> = mutableListOf(),

    @Json(name =  "count")
    val mCount: Int = 0,

    @Json(name =  "datetime_created")
    val mDatetimeCreated: String? = null,

    @Json(name =  "group_id")
    val mGroupId: Any? = null,

    @Json(name =  "group_path_word")
    val mGroupPathWord: String = "",

    @Json(name =  "img_type")
    val mImageType: Int? = null,

    @Json(name =  "index")
    val mIndex: Int = 0,

    @Json(name =  "is_long")
    val mIsLong: Boolean = false,

    @Json(name =  "name")
    val mName: String = "",

    @Json(name =  "news")
    val mNews: String = "",

    @Json(name =  "next")
    val mNext: String = "",

    @Json(name =  "ordered")
    val mOrdered: Int = 0,

    @Json(name =  "prev")
    val mPrev: String = "",

    @Json(name =  "size")
    val mSize: Int = 0,

    @Json(name =  "type")
    val mType: Int = 0,

    @Json(name =  "uuid")
    val mUuid: String? = null,

    @Json(name =  "words")
    var mWords: MutableList<Int> = mutableListOf()
)

internal fun Chapter.getSortedContets() = mWords.zip(mContents).sortedBy { it.first }.map { it.second }.toMutableList()