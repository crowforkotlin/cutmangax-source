package com.crow.module_discover.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_discover.model.resp.novel_tag.Ordering
import com.crow.module_discover.model.resp.novel_tag.Theme
import com.crow.module_discover.model.resp.novel_tag.Top


@Serializable
data class DiscoverNovelTagResp(

    @SerialName("ordering")
    val mOrdering: List<Ordering> = emptyList(),

    @SerialName("theme")
    val mTheme: List<Theme> = emptyList(),

    @SerialName("top")
    val mTop: List<Top> = emptyList()
)