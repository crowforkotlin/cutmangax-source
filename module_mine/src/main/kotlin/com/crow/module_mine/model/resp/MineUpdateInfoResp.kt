package com.crow.module_mine.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_mine.model.resp.user_info.Gender
import com.crow.module_mine.model.resp.user_info.Info


/**
 * User update info resp
 *
 * @property mGenders 性别集
 * @property mInfo 用户信息
 * @constructor Create empty User update info resp
 */

@Serializable
data class MineUpdateInfoResp(

    @SerialName("genders")
    val mGenders: List<Gender> = emptyList(),

    @SerialName("info")
    val mInfo: Info? = null
)