package com.crow.module_bookshelf.model.bean

data class MangaAdapterBean(
    val mUuid: String,
    val mPathword: String,
    val mName: String,
    val mCover: String,
    val mDatetimeUpdated: String?,
    val mLastBrowerName: String?,
    val mLastChapterName: String,
    val mIsComic: Boolean,
)
