package com.crow.module_bookshelf.model.resp.bookshelf_novel


import com.crow.module_bookshelf.model.resp.bookshelf.LastBrowse
import com.squareup.moshi.Json


data class BookshelfNovelResults (

    @Json(name =  "book")
    val mNovel: Novel? = null,

    @Json(name =  "last_browse")
    val mLastBrowse: LastBrowse? = null,

    @Json(name =  "uuid")
    val mUuid: Int? = 0
)