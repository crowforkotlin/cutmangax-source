package com.crow.module_main.network

import com.crow.mangax.model.MangaXStrings
import com.crow.module_main.model.resp.MainAppUpdateHistoryResp
import kotlinx.coroutines.flow.Flow
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Streaming
import retrofit2.http.Url

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_main/src/main/kotlin/com/crow/module_main/network
 * @Time: 2023/3/13 23:39
 * @Author: CrowForKotlin
 * @Description: ContainerService
 * @formatter:on
 **************************/
interface AppService {

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getUpdateInfoA(@Url url: String = MangaXStrings.Repository.UPDATE_INFO_A): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getUpdateInfoB(@Url url: String = MangaXStrings.Repository.UPDATE_INFO_B): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getUpdateHistory(@Url url: String = MangaXStrings.Repository.UpdateHistory): Flow<MainAppUpdateHistoryResp>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getGroup(@Url url: String = MangaXStrings.Repository.GROUP): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getCopyHeaderA(@Url url: String = MangaXStrings.Repository.COPY_H_A): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getCopyHeaderB(@Url url: String = MangaXStrings.Repository.COPY_H_B): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getHotHeaderA(@Url url: String = MangaXStrings.Repository.HOT_H_A): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getHotHeaderB(@Url url: String = MangaXStrings.Repository.HOT_H_B): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getSiteA(@Url url: String = MangaXStrings.Repository.SITE_A): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getSiteB(@Url url: String = MangaXStrings.Repository.SITE_B): Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getNoticeA(@Url url: String = MangaXStrings.Repository.NOTICE_A) : Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getNoticeB(@Url url: String = MangaXStrings.Repository.NOTICE_B) : Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getKeyA(@Url url: String = MangaXStrings.Repository.KEY_A) : Flow<ResponseBody>

    @GET
    @Headers("${MangaXStrings.PMXAPI}:3")
    fun getKeyB(@Url url: String = MangaXStrings.Repository.KEY_B) : Flow<ResponseBody>

    @GET
    @Streaming
    @Headers("${MangaXStrings.PMXAPI}:3")
    suspend fun getApp(@Url url: String): ResponseBody
}