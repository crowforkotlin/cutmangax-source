package com.crow.module_discover.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult


@Serializable
data class DiscoverComicHomeResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<DiscoverComicHomeResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)