package com.crow.module_home.model.resp.homepage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.homepage.results.AuthorResult
import com.crow.module_home.model.resp.homepage.results.FreeTypeResult
import com.crow.module_home.model.resp.homepage.results.ThemeResult


/**
 * Finish comic
 *
 * @property mName 漫画名称
 * @property mPathWord 路径词
 * @property mFreeType 免费 和 付费
 * @property mAuthorResult 作者
 * @property mTheme 主题
 * @property mImageUrl 图片路径
 * @property mPopular 热度
 * @property mDatetimeUpdated 更新日期
 * @constructor Create empty Finish comic
 */

@Serializable
data class FinishComic(

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("free_type")
    val mFreeType: FreeTypeResult? = null,

    @SerialName("author")
    val mAuthorResult: List<AuthorResult> = emptyList(),

    @SerialName("theme")
    val mTheme: List<ThemeResult> = emptyList(),

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",
)