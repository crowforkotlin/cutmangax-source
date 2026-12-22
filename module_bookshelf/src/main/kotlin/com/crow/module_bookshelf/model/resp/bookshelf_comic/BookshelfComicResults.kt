package com.crow.module_bookshelf.model.resp.bookshelf_comic

import com.crow.module_bookshelf.model.resp.bookshelf.LastBrowse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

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
    val mUuid: Int? = 0,
)
