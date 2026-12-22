package com.crow.module_anime.network

import android.util.Base64
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_anime.model.entity.AccountEntity
import com.crow.module_anime.model.req.RegReq
import com.crow.module_anime.model.resp.discover.DiscoverPageResp
import com.crow.module_anime.model.resp.login.UserLoginResp
import com.crow.module_anime.tools.AnimeDiag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.JsonElement
import kotlin.random.Random

class AnimeRepository(
    val service: AnimeService,
) {
    fun getSite() = service.getSite().flowOn(Dispatchers.IO)

    fun getVideo(
        pathword: String,
        chapterUUID: String,
    ) = service.getVideo(pathword, chapterUUID)

    fun getAnimeChapterList(pathword: String) = service.getAnimeChapterList(pathword).flowOn(Dispatchers.IO)

    fun getAnimeInfoPage(pathword: String) = service.getAnimeInfo(pathword).flowOn(Dispatchers.IO)

    fun getSearchPage(
        query: String,
        offset: Int,
        limit: Int,
    ) = service.getSearchPage(query, offset, limit).flowOn(Dispatchers.IO)

    fun getAnimeDiscoverPage(
        order: String,
        year: String,
        theme: String,
        offset: Int,
        limit: Int,
    ): Flow<MangaXResultResp<DiscoverPageResp>> =
        service
            .getAnimHome(
                order = order,
                year = year,
                theme = theme,
                offset = offset,
                limit = limit,
            ).flowOn(Dispatchers.IO)

    /** 番剧筛选项（h5/filter）：探测「类别」接口是否存在时用 */
    fun getAnimeTag(type: Int = 1) = service.getAnimeTag(type).flowOn(Dispatchers.IO)

    fun reg(regReq: RegReq): Flow<MangaXResultResp<JsonElement>> {
        // 只记主机与登录态，不记用户名：诊断需要的是"请求到哪、有没有 token"，不是账号。
        AnimeDiag.log("reg -> host=${MangaXStrings.URL.HotManga}")
        return service
            .reg(regReq)
            .flowOn(Dispatchers.IO)
            .onEach { value ->
                // 不打印响应体：注册/登录响应含 token 与账号信息，落在文件里等于泄露。
                AnimeDiag.log("reg <- code=${value.mCode} message=${value.mMessage}")
            }.onCompletion { cause -> cause?.let { AnimeDiag.log("reg !! ${it::class.simpleName}: ${it.message}") } }
    }

    fun login(
        username: String,
        password: String,
    ): Flow<MangaXResultResp<JsonElement>> {
        val salt = Random.nextInt(10000).toString()
        val encodePwd = Base64.encode("$password-$salt".toByteArray(), Base64.DEFAULT).decodeToString()
        // salt 与密码一起参与登录签名，写进日志等于泄露可重放的凭据，这里只记主机。
        AnimeDiag.log("login -> host=${MangaXStrings.URL.HotManga} userLen=${username.length}")

        return service
            .login(
                username = username,
                password = encodePwd,
                salt = salt,
            ).flowOn(Dispatchers.IO)
            .onEach { value ->
                AnimeDiag.log("login <- code=${value.mCode} message=${value.mMessage}")
                if (value.mCode == 200) {
                    val user = toTypeEntity<UserLoginResp>(value.mResults)
                    AnimeDiag.log("login parse user=${user != null} token=${if (user?.mToken.isNullOrEmpty()) "EMPTY" else "OK"}")
                    if (user != null) {
                        DataStoreAgent.DATA_USER_RELA.asyncEncode(
                            toJson(
                                AccountEntity(
                                    mUsername = user.mUsername ?: return@onEach,
                                    mPassword = "",
                                    mToken = user.mToken,
                                ),
                            ),
                        )
                    }
                }
            }.onCompletion { cause -> cause?.let { AnimeDiag.log("login !! ${it::class.simpleName}: ${it.message}") } }
    }
}
