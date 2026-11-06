package com.crow.module_home.model.resp.search


import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult


/**
 * Novel search resp
 *
 * @property mLimit 偏移量
 * @property mList 结果集
 * @property mOffset 起始位置
 * @property mTotal 总数
 * @constructor Create empty Novel search resp
 */

@Serializable
data class SearchNovelResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<SearchNovelResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)