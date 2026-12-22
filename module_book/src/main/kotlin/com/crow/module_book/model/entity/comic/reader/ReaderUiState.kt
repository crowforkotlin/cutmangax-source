package com.crow.module_book.model.entity.comic.reader

data class ReaderUiState(
    val mReaderMode: Int = 0,
    val mReaderContent: ReaderContent? = null,
    val mChapterID: Int = 0,
    val mTotalPages: Int = 0,
    val mCurrentPagePos: Int = 0,
    val mCurrentPagePosOffset: Int = 0,
)
