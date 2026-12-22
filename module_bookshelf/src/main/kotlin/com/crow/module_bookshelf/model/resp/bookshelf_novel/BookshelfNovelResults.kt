package com.crow.module_bookshelf.model.resp.bookshelf_novel

import com.crow.module_bookshelf.model.resp.bookshelf.LastBrowse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BookshelfNovelResults(
    @SerialName("book")
    val mNovel: Novel? = null,
    @SerialName("last_browse")
    val mLastBrowse: LastBrowse? = null,
    @SerialName("uuid")
    val mUuid: Int? = 0,
)
