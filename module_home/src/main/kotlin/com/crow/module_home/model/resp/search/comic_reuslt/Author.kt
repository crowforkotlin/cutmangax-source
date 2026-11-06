package com.crow.module_home.model.resp.search.comic_reuslt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Author
 *
 * @property mAlias 作者别名
 * @property mName 作者笔名
 * @property mPathword 关键词
 * @constructor Create empty Author
 */

@Serializable
data class Author(

    @SerialName("alias")
    val mAlias: String = "",

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathword: String? = null
)