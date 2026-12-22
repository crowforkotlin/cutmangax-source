package com.crow.module_mine.model

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.module_mine.model.resp.MineLoginResultsOkResp
import com.crow.module_mine.model.resp.MineResultErrorResp
import com.crow.module_mine.model.resp.MineResultsResp
import com.crow.module_mine.model.resp.MineUpdateInfoResp
import java.io.File

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/model
 * @Time: 2023/3/18 21:17
 * @Author: CrowForKotlin
 * @Description: UserIntent
 * @formatter:on
 **************************/
open class MineIntent : BaseMviIntent() {
    data class Login(
        var username: String = "",
        var password: String = "",
        val mineResultOkResp: MangaXMineAccountEntity? = null,
        val mineResultErrorResp: MineResultErrorResp? = null,
    ) : MineIntent()

    data class Reg(
        var username: String = "",
        var password: String = "",
        val mineResultsResp: MineResultsResp? = null,
        val mineResultErrorResp: MineResultErrorResp? = null,
    ) : MineIntent()

    data class GetAccountUpdateInfo(
        val resp: MineUpdateInfoResp? = null,
    ) : MineIntent()

    data class GetMineInfo(
        val userInfo: MineLoginResultsOkResp? = null,
    ) : MineIntent()

    data class UploadIcon(
        val file: File,
        val url: String? = null,
    ) : MineIntent()

    data class UpdateInfo(
        val nickname: String? = null,
        val gender: Int? = null,
        val avatar: String? = null,
        val message: String? = null,
    ) : MineIntent()
}
