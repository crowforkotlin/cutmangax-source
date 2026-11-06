package com.crow.module_home.model.resp.homepage.results

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Hot comic result
 *
 * @property mName 漫画名称
 * @property mPathWord 路径词
 * @property mAuthorResult 作者集
 * @property mTheme 主题
 * @property mImageUrl 图片路径
 * @property mImageType 图片类型
 * @property mPopular 热度（应该是浏览量）
 * @constructor Create empty Hot comic result
 */

@Serializable
data class ComicResultXX(
    @SerialName("name")
    var mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("author")
    val mAuthorResult: List<AuthorResult> = emptyList(),

    @SerialName("img_type")
    val mImageType: Int? = null,

    @SerialName("theme")
    val mTheme: List<ThemeResult> = emptyList(),

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,
)