package com.crow.module_book.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings.PATH_WORD
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.mangax.model.resp.MangaXNullableResultResp
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_book.model.resp.ComicBrowserResp
import com.crow.module_book.model.resp.ComicCommentListResp
import com.crow.module_book.model.resp.ComicCommentResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.NovelBrowserResp
import com.crow.module_book.model.resp.NovelCatelogueResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.comic_comment_total.ComicTotalCommentResp
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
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
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyDetailHeader,
    ): Flow<MangaXResultResp<ComicInfoResp>>

    // 获取漫画章节列表
    @GET(URL.ComicChapter)
    fun getComicChapter(
        @Path(PATH_WORD) pathword: String,
        @Path("group") group: String,
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyDetailHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 获取漫画内容（`/chapter/{uuid}` 对游客返回全部页面，不再按登录态分支）
    @GET(URL.ComicPage)
    fun getComicPage(
        @Path(PATH_WORD) pathword: String,
        @Path("uuid") uuid: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyDetailHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 同步漫画阅读记录到主站（api.*）：详情组主机上的 /chapter/{uuid} 不写 browse 表，
    // 登录态阅读时发一次官方同款 chapter2 请求即可让服务端记录进度并同步到历史与书架 NEW。
    @GET(URL.ComicReadSync)
    fun syncComicReadProgress(
        @Path(PATH_WORD) pathword: String,
        @Path("uuid") uuid: String,
        @Query("in_mainland") inMainland: Boolean = true,
        @Query("request_id") requestId: String =
            java.util.UUID
                .randomUUID()
                .toString(),
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    // 获取当前漫画已浏览的记录
    //
    // 必须留在列表组主机（`mCopyHeader`）：详情组主机上的 `query` 不返回 `browse` 键，
    // 而"继续阅读"要用 `browse.chapterId` 定位上次读到的章节。缺它会让按钮回退到
    // "从第一章开始"，是静默的数据退化而不是报错。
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
