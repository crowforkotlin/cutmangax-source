package com.crow.module_anime.network

import kotlinx.serialization.json.JsonElement
import androidx.annotation.IntRange
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_anime.model.req.RegReq
import com.crow.module_anime.model.resp.chapter.AnimeChapterResp
import com.crow.module_anime.model.resp.discover.DiscoverPageResp
import com.crow.module_anime.model.resp.info.AnimeInfoResp
import com.crow.module_anime.model.resp.search.SearchResp
import com.crow.module_anime.model.resp.site.SiteResp
import com.crow.module_anime.model.resp.video.AnimeVideoResp
import kotlinx.coroutines.flow.Flow
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface AnimeService {

    @GET(MangaXStrings.URL.HotManga_AnimeChapterList)
    fun getAnimeChapterList(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<AnimeChapterResp>>

    @GET(MangaXStrings.URL.HotManga_AnimeInfoPage)
    fun getAnimeInfo(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<AnimeInfoResp>>

    @GET(MangaXStrings.URL.HotManga_AnimePage)
    fun getAnimHome(
        @Query("ordering") order: String,
        @Query("year") year: String,
        // 类别筛选：与漫画 / 轻小说同为 theme=<path_word>，空串表示"全部"
        @Query("theme") theme: String = "",
        @Query("offset") offset: Int,
        @Query("limit") @IntRange(from = 1, to = 50) limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<DiscoverPageResp>>

    /** 番剧筛选项：与漫画 / 轻小说的 h5/filter 同源，是否存在待实测 */
    @GET(MangaXStrings.URL.DiscoverAnimeTag)
    fun getAnimeTag(
        @Query("type") type: Int = 1,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    @POST(MangaXStrings.URL.HotManga_Reg)
    fun reg(
        @Body regReq: RegReq,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    @POST(MangaXStrings.URL.HotManga_Login)
    @FormUrlEncoded
    fun login(
        @Field("username") username: String,
        @Field("password") password: String,
        @Field("salt") salt: String,
        @Field("source") source: String = "Offical",
        @Field("platform") platform: String = "1",
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    @GET(MangaXStrings.URL.HotManga_AnimeVideo)
    fun getVideo(
        @Path(MangaXStrings.PATH_WORD) pathword: String,
        @Path("chapter_uuid") chapterUUID: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<AnimeVideoResp>>

    @GET(MangaXStrings.URL.HotManga_Site)
    fun getSite(
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<SiteResp>>

    @GET(MangaXStrings.URL.HotManga_Search)
    fun getSearchPage(
        @Query("q") query: String,
        @Query("offset") offset: Int,
        @Query("limit") @IntRange(from = 1, to = 50) limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mHotHeader,
    ): Flow<MangaXResultResp<SearchResp>>
}
