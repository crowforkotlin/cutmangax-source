package com.crow.module_bookshelf.model.resp.bookshelf

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable





@Serializable
data class LastBrowse(

    @SerialName("last_browse_id")
    val mLastBrowseId: String? = null,

    @SerialName("last_browse_name")
    val mLastBrowseName: String? = null
)