
package com.crow.module_mine.network

import kotlinx.serialization.json.JsonElement
import android.util.Base64
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.network.asMultipartBodyPart
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.resp.MangaXNullableResultResp
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_mine.model.resp.MineLoginResultsOkResp
import com.crow.module_mine.model.resp.MineUpdateInfoResp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import java.io.File
import kotlin.random.Random

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/network
 * @Time: 2023/3/18 21:20
 * @Author: CrowForKotlin
 * @Description: UserRepository
 * @formatter:on
 **************************/
class MineRepository(val service: MineService) {

    fun login(username: String, password: String) : Flow<MangaXResultResp<JsonElement>> {
        val salt = Random.nextInt(10000).toString()
        val encodePwd = Base64.encode("$password-$salt".toByteArray(), Base64.DEFAULT).decodeToString()
        return service.login(username, encodePwd, salt).onEach { value ->
            if (value.mCode != 200) { return@onEach }
            val resp = toTypeEntity<MineLoginResultsOkResp>(value.mResults) ?: return@onEach
            val accountEntity = MangaXMineAccountEntity(
                mUsername = resp.mUsername ?: "null",
                mPassword = resp.mPassword,
                mNickname = resp.mNickname ?: "null",
                mGender = null,
                mIcon = resp.mIconUrl,
                mToken = resp.mToken ?: "null",
                mCreateDate = resp.mDatetimeCreated ?: "null",
            )
            appMangaXDatabase.mMineDao.upSertAccount(accountEntity)
            DataStoreAgent.DATA_USER.asyncEncode(toJson(accountEntity))
        }.flowOn(Dispatchers.IO)
    }

    fun getAccountUpdateInfo(): Flow<MangaXResultResp<MineUpdateInfoResp>> {
        return service.getUserUpdateInfo()
            .onEach { resp ->
                if (resp.mCode != 200) return@onEach
                resp.mResults.mInfo?.apply {
                    appMangaXDatabase.mMineDao.updateAccount((appMangaXDatabase.mMineDao.findAccount(MangaXPreferencesConfig.mCopyName) ?: return@onEach).copy(
                        mGender = mGender?.mDisplay.orEmpty(),
                    ))
                }
            }
            .flowOn(Dispatchers.IO)
    }

    fun getUserInfo() = service.getUserInfo().flowOn(Dispatchers.IO)
    fun reg(username: String, password: String): Flow<MangaXResultResp<JsonElement>> {
        return service.reg(username, password).flowOn(Dispatchers.IO)
    }


    fun updateInfo(nickname: String?, avatar: String?, gender: Int?): Flow<MangaXNullableResultResp<JsonElement?>> {
        return service.updateInfo(nickname, avatar, gender)
            .flowOn(Dispatchers.IO)
    }
    fun uploadIcon(file: File): Flow<MangaXResultResp<JsonElement>> {
        return service.uploadIcon(file.name, file.asMultipartBodyPart("files"))
            .onEach { resp ->
                if (resp.mCode != 200) return@onEach
                appMangaXDatabase.mMineDao.updateAccount((appMangaXDatabase.mMineDao.findAccount(
                    MangaXPreferencesConfig.mCopyName) ?: return@onEach).copy(
                    mIcon = resp.mResults.toString()
                ))
            }
            .flowOn(Dispatchers.IO)
    }
}