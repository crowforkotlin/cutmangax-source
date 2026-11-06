package com.crow.module_bookshelf.model.resp.bookshelf_comic


import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_bookshelf.model.resp.bookshelf.LastBrowse


@Serializable
data class BookshelfComicResults(

    @SerialName("b_folder")
    val mBFolder: Boolean = false,

    @SerialName("comic")
    val mComic: Comic? = null,

    @SerialName("folder_id")
    val mFolderId: JsonElement? = null,

    @SerialName("last_browse")
    val mLastBrowse: LastBrowse? = null,

    @SerialName("name")
    val mName: JsonElement? = null,

    @SerialName("uuid")
    val mUuid: Int? = 0
)