package com.crow.module_bookshelf.model.resp

import com.crow.module_bookshelf.model.resp.bookshelf_comic.BookshelfComicResults
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BookshelfComicResp(
    @SerialName("limit")
    val mLimit: Int = 0,
    @SerialName("list")
    val mList: List<BookshelfComicResults> = emptyList(),
    @SerialName("offset")
    val mOffset: Int = 0,
    @SerialName("total")
    val mTotal: Int = 0,
)
