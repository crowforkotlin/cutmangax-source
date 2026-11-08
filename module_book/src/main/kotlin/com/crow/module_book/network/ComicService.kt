package com.crow.module_book.network

import kotlinx.serialization.json.JsonElement
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings.PATH_WORD
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.mangax.model.resp.MangaXNullableResultResp
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_book.model.resp.ComicBrowserResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.NovelBrowserResp
import com.crow.module_book.model.resp.NovelCatelogueResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.ComicCommentListResp
import com.crow.module_book.model.resp.ComicCommentResp
import com.crow.module_book.model.resp.comic_comment_total.ComicTotalCommentResp
import kotlinx.coroutines.flow.Flow
import okhttp3.ResponseBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_comic/src/main/kotlin/com/crow/module_comic/network
 * @Time: 2023/3/15 0:15
 * @Author: CrowForKotlin
 * @Description: ComicService
 * @formatter:on
 **************************/
interface ComicService {

    // 获取漫画信息
    @GET(URL.ComicInfo)
    fun getComicInfo(
        @Path(PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<ComicInfoResp>>

    // 获取漫画章节列表
    @GET(URL.ComicChapter)
    fun getComicChapter(
        @Path(PATH_WORD) pathword: String,
        @Path("group") group: String,
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 获取漫画内容（登录态：全页）
    @GET(URL.ComicPage)
    fun getComicPage(
        @Path(PATH_WORD) pathword: String,
        @Path("uuid") uuid: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 获取漫画内容（游客：服务端只给 5 张试看图，但不会 401）
    @GET(URL.ComicPageGuest)
    fun getComicPageAsGuest(
        @Path(PATH_WORD) pathword: String,
        @Path("uuid") uuid: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 获取当前漫画已浏览的记录
    @GET(URL.ComicBrowserHistory)
    fun getComicBrowserHistory(
        @Path(PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<ComicBrowserResp>>

    // 获取小说信息
    @GET(URL.NovelInfo)
    fun getNovelInfo(
        @Path(PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<NovelInfoResp>>

    // 获取小说章节
    @GET(URL.NovelChapter)
    fun getNovelChapter(
        @Path(PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 获取小说内容 会得到一个txt文本
    @GET
    fun getNovelPage(
        @Url url: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<ResponseBody>

    // 获取小说目录
    // 只保留按卷取目录：`/volumes` 只给卷元数据，章节目录在 `/volume/{id}` 里。
    // 之前还有一个硬编码 `volume/1847` 的重载，会取到别的书的卷，已删除。
    @GET("${URL.NovelCatelogue_BASE}{volumeId}")
    fun getNovelCatelogueByVolume(
        @Path(PATH_WORD) pathword: String,
        @Path("volumeId") volumeId: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<NovelCatelogueResp>>

    // 获取当前小说已浏览记录
    @GET(URL.NovelBrowserHistory)
    fun getNovelBrowserHistory(
        @Path(PATH_WORD) pathword: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<NovelBrowserResp>>

    @POST(URL.ComicAddToBookshelf)
    @FormUrlEncoded
    fun addComicToBookshelf(
        @Field("comic_id") comicId: String,
        @Field("is_collect") isCollect: Int,
        @Field("_update") update: Boolean = true,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXNullableResultResp<JsonElement?>>

    @POST(URL.NovelAddToBookshelf)
    @FormUrlEncoded
    fun addNovelToBookshelf(
        @Field("book_id") novelId: String,
        @Field("is_collect") isCollect: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXNullableResultResp<JsonElement?>>

    @GET(URL.ComicCommentList)
    fun getComicComment(
        @Query("chapter_id") chapterId: String,
        @Query("offset") position: Int,
        @Query("limit") pagesize: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<ComicCommentListResp>>

    @POST(URL.ComicCommentSubmit)
    @FormUrlEncoded
    fun submitComment(
        @Field("chapter_id") chapterId: String,
        @Field("roast") content: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXNullableResultResp<ComicCommentResp?>>


    @GET(URL.ComicTotalComment)
    fun getComicTotalComment(
        @Query("comic_id") comicId: String,
        @Query("offset") position: Int,
        @Query("limit") pagesize: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<ComicTotalCommentResp>>

    @POST(URL.ComicTotalCommentSubmit)
    @FormUrlEncoded
    fun submitTotalComment(
        @Field("comic_id") comicId: String,
        @Field("comment") comment: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXNullableResultResp<JsonElement?>>
}
