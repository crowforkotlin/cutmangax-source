package com.crow.module_bookshelf.model.resp.bookshelf_comic


import com.crow.module_bookshelf.model.resp.bookshelf.LastBrowse
import com.squareup.moshi.Json


data class BookshelfComicResults(

    @Json(name =  "b_folder")
    val mBFolder: Boolean = false,

    @Json(name =  "comic")
    val mComic: Comic? = null,

    @Json(name =  "folder_id")
    val mFolderId: Any? = null,

    @Json(name =  "last_browse")
    val mLastBrowse: LastBrowse? = null,

    @Json(name =  "name")
    val mName: Any? = null,

    @Json(name =  "uuid")
    val mUuid: Int? = 0
)