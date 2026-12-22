package com.crow.module_mine.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXNullableResultResp
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_mine.model.resp.MineLoginResultsOkResp
import com.crow.module_mine.model.resp.MineUpdateInfoResp
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import okhttp3.MultipartBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/network
 * @Time: 2023/3/18 21:20
 * @Author: CrowForKotlin
 * @Description: UserService
 * @formatter:on
 **************************/
interface MineService {
    @POST(MangaXStrings.URL.Login)
    @FormUrlEncoded
    fun login(
        @Field("username") username: String,
        @Field("password") password: String,
        @Field("salt") salt: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    @POST(MangaXStrings.URL.Reg)
    @FormUrlEncoded
    fun reg(
        @Field("username") username: String,
        @Field("password") password: String,
        @Field("source") source: String = "freeSite",
        @Field("version") version: String = "2024.01.01",
        @Field("platform") platform: String = "1",
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>

    @GET(MangaXStrings.URL.UserUpdateInfo)
    fun getUserUpdateInfo(
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<MineUpdateInfoResp>>

    @GET(MangaXStrings.URL.UserInfo)
    fun getUserInfo(
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<MineLoginResultsOkResp>>

    @POST(MangaXStrings.URL.UserUpdateInfo)
    @FormUrlEncoded
    fun updateInfo(
        @Field("nickname") nickname: String?,
        @Field("avatar") avatar: String?,
        @Field("gender") gender: Int?,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXNullableResultResp<JsonElement?>>

    /**
     * ⦁ 上传头像
     *
     * ⦁ 2024-11-07 00:04:23 周四 上午
     * @author crowforkotlin
     */
    @Multipart
    @POST(MangaXStrings.URL.UploadIcon)
    fun uploadIcon(
        @Part("filename") filename: String,
        @Part file: MultipartBody.Part,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<JsonElement>>
}
