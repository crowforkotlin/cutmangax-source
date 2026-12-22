package com.crow.module_discover.model.resp

import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DiscoverNovelHomeResp(
    @SerialName("limit")
    val mLimit: Int = 0,
    @SerialName("list")
    val mList: List<DiscoverNovelHomeResult> = emptyList(),
    @SerialName("offset")
    val mOffset: Int = 0,
    @SerialName("total")
    val mTotal: Int? = 0,
)
