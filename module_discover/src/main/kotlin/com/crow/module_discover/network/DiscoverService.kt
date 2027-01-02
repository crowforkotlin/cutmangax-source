package com.crow.module_discover.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_discover.model.resp.DiscoverComicHomeResp
import com.crow.module_discover.model.resp.DiscoverComicTagResp
import com.crow.module_discover.model.resp.DiscoverNovelHomeResp
import com.crow.module_discover.model.resp.DiscoverNovelTagResp
import kotlinx.coroutines.flow.Flow
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.Query

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_discover/src/main/kotlin/com/crow/module_discover/network
 * @Time: 2023/3/29 11:29
 * @Author: CrowForKotlin
 * @Description: DiscoverServuce
 * @formatter:on
 **************************/
interface DiscoverService {
    @GET(MangaXStrings.URL.DiscoverComicTag)
    fun getComicTag(
        @Query("type") type: Int = 1,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<DiscoverComicTagResp>>

    @GET(MangaXStrings.URL.DiscoverComicHome)
    fun getComicHome(
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String,
        @Query("theme") theme: String,
        @Query("top") region: String,
        @Query("author") author: String? = null,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<DiscoverComicHomeResp>>

    @GET(MangaXStrings.URL.DiscoverNovelTag)
    fun getNovelTag(
        @Query("type") type: Int = 1,
        // 必须带上同一套请求头：拦截器靠 pmx-api 判断要不要重写 host，
        // 缺了它请求会打到默认域名，出现 SSL 证书校验失败（实测 CertPathValidatorException）
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<DiscoverNovelTagResp>>

    @GET(MangaXStrings.URL.DiscoverNovelHome)
    fun getNovelHome(
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String = "-datetime_updated",
        @Query("theme") theme: String = "",
        @Query("author") author: String? = null,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<DiscoverNovelHomeResp>>
}
