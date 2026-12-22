package com.crow.module_book.model.entity.comic

import kotlinx.serialization.Serializable

@Serializable
data class ComicActivityInfo(
    val mTitle: String = "",
    val mSubTitle: String = "",
    val mPathword: String = "",
    val mComicUuid: String = "",
    val mChapterCurrentUuid: String = "",
    val mChapterNextUuid: String = "",
    val mChapterPrevUuid: String = "",
    val offlineOnly: Boolean = false,
)
