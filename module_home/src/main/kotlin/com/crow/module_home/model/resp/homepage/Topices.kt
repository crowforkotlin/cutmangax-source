package com.crow.module_home.model.resp.homepage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.homepage.results.SeriesResult


/**
 * Topices
 *
 * @property mTitle 标题
 * @property mSeries 系列
 * @property mJournal 杂志年份
 * @property mImageUrl 图片路径
 * @property mPeriod 杂志（第几期）
 * @property mType 类型
 * @property mBrief 备注信息
 * @property mPathWord 路径词
 * @property mDatetimeCreated 创建日期
 * @constructor Create empty Topices
 */

@Serializable
data class Topices(

    @SerialName("title")
    val mTitle: String = "",

    @SerialName("series")
    val mSeries: SeriesResult? = null,

    @SerialName("journal")
    val mJournal: String = "",

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("period")
    val mPeriod: String = "",

    @SerialName("type")
    val mType: Int = 0,

    @SerialName("brief")
    val mBrief: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("datetime_created")
    val mDatetimeCreated: String = "",
)