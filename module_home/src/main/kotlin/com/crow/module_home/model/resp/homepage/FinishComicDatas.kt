package com.crow.module_home.model.resp.homepage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Finish comics
 *
 * @property mResult 漫画结果集
 * @property mTotal 漫画总数
 * @property mLimit 限制的个数
 * @property mOffset 起点
 * @property mPathWord 路径词
 * @property mName "已完结"
 * @property mType "top"
 * @constructor Create empty Finish comics
 */

@Serializable
data class FinishComicDatas(
    @SerialName("list")
    val mResult: List<FinishComic> = emptyList(),

    @SerialName("total")
    val mTotal: Int = 0,

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("name")
    val mName: String = "",

    @SerialName("type")
    val mType: String = "",
) 