package com.crow.module_home.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_home.model.resp.homepage.ComicDatas
import com.crow.module_home.model.resp.homepage.results.PopularComicItem
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import com.crow.module_home.model.resp.homepage.results.Results
import com.crow.module_home.model.resp.search.SearchComicResp
import com.crow.module_home.model.resp.search.SearchNovelResp
import com.crow.module_home.model.resp.search.SearchUpdateResp
import com.crow.module_home.model.resp.topic.TopicResp
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.Path
import retrofit2.http.Query

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_home/src/main/kotlin/com/crow/module_home/network
 * @Time: 2023/3/6 9:13
 * @Author: CrowForKotlin
 * @Description: HomeService
 * @formatter:on
 **************************/
interface HomeService {
    @GET(MangaXStrings.URL.ComicInfo)
    fun getSearchComicUpdate(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyDetailHeader,
    ): Flow<MangaXResultResp<SearchUpdateResp?>>

    @GET(MangaXStrings.URL.NovelInfo)
    fun getSearchNovelUpdate(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<SearchUpdateResp?>>

    @GET(MangaXStrings.URL.HomePage)
    fun getHomePage(
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<Results>>

    @GET(MangaXStrings.URL.RefreshRec)
    fun getRecPage(
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @Query("pos") pos: Int = 3200102,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<ComicDatas<RecComicsResult>>>

    /** 推荐池耗尽后的真分页兜底：按热度降序翻页 */
    @GET(MangaXStrings.URL.DiscoverComicHome)
    fun getPopularComics(
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String = "-popular",
        @Query("theme") theme: String = "",
        @Query("top") region: String = "",
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<ComicDatas<PopularComicItem>>>

    @GET(MangaXStrings.URL.ComicSearch)
    fun doSearchComic(
        @Query("q") keyword: String,
        @Query("q_type") type: String,
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<SearchComicResp>>

    @GET(MangaXStrings.URL.NovelSearch)
    fun doSearchNovel(
        @Query("q") keyword: String,
        @Query("q_type") type: String,
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<SearchNovelResp>>

    @GET(MangaXStrings.URL.ComicTopic)
    fun getTopic(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<TopicResp>>

    @GET(MangaXStrings.URL.ComicTopicInfo)
    fun getTopicInfo(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @Query("offset") start: Int = 0,
        @Query("limit") limit: Int = 0,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>
}
