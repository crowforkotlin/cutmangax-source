package com.crow.module_bookshelf.model.resp

import com.crow.module_bookshelf.model.resp.bookshelf_comic.BookshelfComicResults
import com.squareup.moshi.Json



data class BookshelfComicResp(

    @Json(name =  "limit")
    val mLimit: Int = 0,

    @Json(name =  "list")
    val mList: List<BookshelfComicResults> = emptyList(),

    @Json(name =  "offset")
    val mOffset: Int = 0,

    @Json(name =  "total")
    val mTotal: Int = 0,
)