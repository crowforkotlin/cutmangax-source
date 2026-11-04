package com.crow.module_main.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_main.model.resp.comic_history.ComicHistoryResp
import com.crow.module_main.model.resp.novel_history.NovelHistoryResp
import kotlinx.coroutines.flow.Flow
import okhttp3.MultipartBody
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

interface MainService {

    /**
     * 获取漫画浏览历史记录
     *
     * 2023-10-03 18:58:22 周二 下午
     */
    @GET(MangaXStrings.URL.ComicHistory)
    fun getComicHistory(
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader
    ) : Flow<MangaXResultResp<ComicHistoryResp>>

    /**
     * 获取漫画浏览历史记录
     *
     * 2023-10-03 18:58:22 周二 下午
     */
    @GET(MangaXStrings.URL.NovelHistory)
    fun getNovelHistory(
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader
    ) : Flow<MangaXResultResp<NovelHistoryResp>>
}