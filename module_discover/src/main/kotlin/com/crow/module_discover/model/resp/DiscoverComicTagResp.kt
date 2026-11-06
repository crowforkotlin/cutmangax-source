package com.crow.module_discover.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_discover.model.resp.comic_tag.Ordering
import com.crow.module_discover.model.resp.comic_tag.Theme
import com.crow.module_discover.model.resp.comic_tag.Top


@Serializable
data class DiscoverComicTagResp(
    @SerialName("ordering")
    val ordering: List<Ordering> = emptyList(),
    @SerialName("theme")
    val theme: List<Theme> = emptyList(),
    @SerialName("top")
    val top: List<Top> = emptyList()
)