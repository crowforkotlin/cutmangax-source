package com.crow.module_discover.model.resp.novel_tag

import com.squareup.moshi.Json

data class Theme(
    @Json(name =  "color_h5")
    val colorH5: Any? = null,
    @Json(name =  "count")
    val count: Int = 0,
    @Json(name =  "initials")
    val initials: Int = 0,
    @Json(name =  "logo")
    val logo: Any? = null,
    @Json(name =  "name")
    val name: String = "",
    @Json(name =  "path_word")
    val pathWord: String? = null
)