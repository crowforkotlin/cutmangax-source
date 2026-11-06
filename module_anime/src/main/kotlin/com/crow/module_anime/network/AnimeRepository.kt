package com.crow.module_anime.network

import kotlinx.serialization.json.JsonElement
import android.util.Base64
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.module_anime.model.entity.AccountEntity
import com.crow.module_anime.model.req.RegReq
import com.crow.module_anime.tools.AnimeDiag
import com.crow.module_anime.model.resp.discover.DiscoverPageResp
import com.crow.module_anime.model.resp.login.UserLoginResp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlin.random.Random

class AnimeRepository(val service: AnimeService) {

    fun getSite() = service.getSite().flowOn(Dispatchers.IO)

    fun getVideo(pathword: String, chapterUUID: String) = service.getVideo(pathword, chapterUUID)

    fun getAnimeChapterList(pathword: String) = service.getAnimeChapterList(pathword).flowOn(Dispatchers.IO)

    fun getAnimeInfoPage(pathword: String) = service.getAnimeInfo(pathword).flowOn(Dispatchers.IO)

    fun getSearchPage(query: String, offset: Int, limit: Int) = service.getSearchPage(query, offset, limit).flowOn(Dispatchers.IO)

    fun getAnimeDiscoverPage(
        order: String,
        year: String,
        offset: Int,
        limit: Int
    ): Flow<MangaXResultResp<DiscoverPageResp>> {
        return service.getAnimHome(
            order = order,
            year = year,
            offset = offset,
            limit = limit
        ).flowOn(Dispatchers.IO)
    }

    fun reg(regReq: RegReq): Flow<MangaXResultResp<JsonElement>> {
        AnimeDiag.log("reg -> host=${MangaXStrings.URL.HotManga} user=${regReq.mUsername}")
        return service.reg(regReq)
            .flowOn(Dispatchers.IO)
            .onEach { value ->
                AnimeDiag.log("reg <- code=${value.mCode} message=${value.mMessage} results=${value.mResults.toString().take(300)}")
            }
            .onCompletion { cause -> cause?.let { AnimeDiag.log("reg !! ${it::class.simpleName}: ${it.message}") } }
    }

    fun login(username: String, password: String): Flow<MangaXResultResp<JsonElement>> {
        val salt = Random.nextInt(10000).toString()
        val encodePwd = Base64.encode("$password-$salt".toByteArray(), Base64.DEFAULT).decodeToString()
        AnimeDiag.log("login -> host=${MangaXStrings.URL.HotManga} user=$username salt=$salt")

        return service.login(
            username = username,
            password = encodePwd,
            salt = salt
        )
            .flowOn(Dispatchers.IO)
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
                                    mPassword = user.mUsername,
                                    mToken = user.mToken
                                )
                            )
                        )
                    }
                }
            }
            .onCompletion { cause -> cause?.let { AnimeDiag.log("login !! ${it::class.simpleName}: ${it.message}") } }
    }
}
