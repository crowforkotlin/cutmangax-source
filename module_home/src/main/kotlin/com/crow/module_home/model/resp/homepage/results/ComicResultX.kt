package com.crow.module_home.model.resp.homepage.results

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Hot comic result
 *
 * @property mAuthorResult 作者集
 * @property mImageUrl 图片路径
 * @property mDatetimeUpdated 更新日期
 * @property mImageType 图片类型
 * @property mLastChapterName 当前（第几话）名称
 * @property mName 漫画名称
 * @property mPathWord 路径词
 * @property mPopular 热度（应该是浏览量）
 * @constructor Create empty Hot comic result
 */

@Serializable
data class ComicResultX(

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("author")
    val mAuthorResult: List<AuthorResult> = emptyList(),

    // Server no longer sends img_type; keep the property optional so the
    // whole home payload does not fail to parse.
    @SerialName("img_type")
    val mImageType: Int? = null,

    @SerialName("theme")
    val mTheme: List<ThemeResult> = emptyList(),

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",

    @SerialName("last_chapter_name")
    val mLastChapterName: String = "",
)