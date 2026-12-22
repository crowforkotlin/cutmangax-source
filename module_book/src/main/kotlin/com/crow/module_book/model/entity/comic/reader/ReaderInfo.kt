package com.crow.module_book.model.entity.comic.reader

data class ReaderInfo(
    val mChapterIndex: Int = 0,
    val mChapterUuid: String = "",
    val mChapterName: String = "",
    val mChapterCount: Int = 0,
    val mChapterUpdate: String = "",
    val mNextUUID: String = "",
    val mPrevUUID: String? = null,
)
