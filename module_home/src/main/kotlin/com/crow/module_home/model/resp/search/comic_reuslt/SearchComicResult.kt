package com.crow.module_home.model.resp.search.comic_reuslt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Result
 *
 * @property mAlias 漫画别名
 * @property mAuthor 作者集
 * @property mImageUrl 图片路径
 * @property mImgType 图片类型 0和1 暂时未知区别
 * @property mName 漫画名称
 * @property mPathWord 关键词
 * @property mPopular
 * @constructor Create empty Result
 */

@Serializable
data class SearchComicResult (

    @SerialName("alias")
    val mAlias: String = "",

    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("img_type")
    val mImgType: Int = 0,

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int? = 0
)