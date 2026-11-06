package com.crow.module_home.model.resp.homepage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.homepage.results.PathwordResult


/**
 * Banner
 *
 * @property mBrief 备注信息（可做标题）
 * @property mComic
 * @property mImgUrl 图片URL
 * @property mOutUuid 路由参数
 * @property mType 类型 （1 ：小说） （3 和 4 为 工具和广告）
 * @constructor Create empty Banner
 */

@Serializable
data class Banner(

    @SerialName("brief")
    val mBrief: String = "",

    @SerialName("comic")
    val mComic: PathwordResult? = null,

    @SerialName("cover")
    val mImgUrl: String? = null,

    @SerialName("out_uuid")
    val mOutUuid: String? = null,

    @SerialName("type")
    val mType: Int = 0,
)