package com.crow.module_home.model.resp.homepage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.homepage.results.ComicResultX


/**
 * New comic
 *
 * @property mName 漫画名称
 * @property mDatetimeCreated 创建日期
 * @property mComic 新漫画结果集
 * @constructor Create empty New comic
 */

@Serializable
data class NewComic(

    @SerialName("name")
    val mName: String = "",

    @SerialName("datetime_created")
    val mDatetimeCreated: String? = null,

    @SerialName("comic")
    val mComic: ComicResultX? = null,
)

