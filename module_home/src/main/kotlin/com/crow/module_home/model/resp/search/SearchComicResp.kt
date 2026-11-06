package com.crow.module_home.model.resp.search


import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult


/**
 * Comic search resp
 *
 * @property mLimit 偏移量
 * @property mList  结果集
 * @property mOffset 起始位置
 * @property mTotal 总数
 * @constructor Create empty Comic search resp
 */
@Serializable
data class SearchComicResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<SearchComicResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int? = 0
)