package com.crow.module_bookshelf.model.resp.bookshelf_novel


import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_bookshelf.model.resp.bookshelf.LastBrowse


@Serializable
data class BookshelfNovelResults (

    @SerialName("book")
    val mNovel: Novel? = null,

    @SerialName("last_browse")
    val mLastBrowse: LastBrowse? = null,

    @SerialName("uuid")
    val mUuid: Int? = 0
)