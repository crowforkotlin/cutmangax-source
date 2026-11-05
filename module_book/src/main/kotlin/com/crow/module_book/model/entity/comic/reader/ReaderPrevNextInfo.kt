package com.crow.module_book.model.entity.comic.reader

data class ReaderPrevNextInfo(
    val mChapterID: Int = 0,
    val mChapterPagePos: Int = 0,
    val mUuid: String = "",
    val mIsNext: Boolean = false,
    val mInfo: String? = null
)
