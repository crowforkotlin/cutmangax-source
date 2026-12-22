package com.crow.module_bookshelf.model.resp

import com.crow.module_bookshelf.model.resp.bookshelf_novel.BookshelfNovelResults
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BookshelfNovelResp(
    @SerialName("limit")
    val mLimit: Int = 0,
    @SerialName("list")
    val mList: List<BookshelfNovelResults> = emptyList(),
    @SerialName("offset")
    val mOffset: Int = 0,
    @SerialName("total")
    val mTotal: Int? = 0,
)
