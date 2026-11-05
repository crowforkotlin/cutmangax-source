package com.crow.module_main.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_main.model.resp.MainAppUpdateHistoryResp
import com.crow.module_main.model.resp.MainAppUpdateInfoResp
import com.crow.module_main.model.resp.MainHeaderResp
import com.crow.module_main.model.resp.MainNoticeResp
import com.crow.module_main.model.resp.MainSiteResp
import okhttp3.ResponseBody

open class AppIntent : BaseMviIntent() {

    // 获取更新历史记录
    data class GetUpdateHistory(val resp: MainAppUpdateHistoryResp? = null) : AppIntent()

    // 获取更新信息
    data class GetUpdateInfoA(val key: String = "", val resp: MainAppUpdateInfoResp? = null) : AppIntent()
    data class GetUpdateInfoB(val key: String = "", val appUpdateResp: MainAppUpdateInfoResp? = null) : AppIntent()

    // 获取群信息
    data class GetGroup(val key: String = "", val link: String? = null) : AppIntent()

    // 获取站点
    data class GetDynamicSiteA(val key: String = "", val resp: MainSiteResp? = null) : AppIntent()
    data class GetDynamicSiteB(val key: String = "", val resp: MainSiteResp? = null) : AppIntent()

    // 获取通知
    data class GetNoticeA(val key: String = "", val resp: MainNoticeResp? = null) : AppIntent()
    data class GetNoticeB(val key: String = "", val resp: MainNoticeResp? = null) : AppIntent()

    // 获取Copy请求头
    data class GetCopyHeaderA(val key: String = "", val resp: MainHeaderResp? = null) : AppIntent()
    data class GetCopyHeaderB(val key: String = "", val resp: MainHeaderResp? = null) : AppIntent()

    data class GetHotHeaderA(val key: String = "", val resp: MainHeaderResp? = null) : AppIntent()
    data class GetHotHeaderB(val key: String = "", val resp: MainHeaderResp? = null) : AppIntent()

    data class GetKeyA(val nextIntent: AppIntent? = null, val resp: ResponseBody? = null): AppIntent()
    data class GetKeyB(val nextIntent: AppIntent? = null, val resp: ResponseBody? = null): AppIntent()

    class GetKeyAs(vararg val nextIntent: AppIntent?, val resp: ResponseBody? = null): AppIntent()

}