package com.crow.module_bookshelf.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_bookshelf.model.resp.bookshelf_novel.BookshelfNovelResults



@Serializable
data class BookshelfNovelResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<BookshelfNovelResults> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)