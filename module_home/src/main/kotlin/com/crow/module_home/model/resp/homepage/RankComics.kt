package com.crow.module_home.model.resp.homepage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.homepage.results.ComicResultXX


/**
 * Rank comics
 *
 * @property mSort 排序编号
 * @property mSortLast
 * @property mRiseSort
 * @property mRiseNum 上升的排名
 * @property mDateType 日期类型
 * @property mPopular 热度
 * @property mComic 漫画集
 * @constructor Create empty Rank comics
 */

@Serializable
data class RankComics(

    @SerialName("sort")
    val mSort: Int = 0,

    @SerialName("sort_last")
    val mSortLast: Int = 0,

    @SerialName("rise_sort")
    val mRiseSort: Int = 0,

    @SerialName("rise_num")
    val mRiseNum: Int = 0,

    @SerialName("date_type")
    val mDateType: Int = 0,

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("comic")
    val mComic: ComicResultXX? = null,
)
