
package com.crow.module_mine.network

import android.util.Base64
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.network.asMultipartBodyPart
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.mangax.database.entity.forStorage
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.resp.MangaXNullableResultResp
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_mine.model.resp.MineLoginResultsOkResp
import com.crow.module_mine.model.resp.MineUpdateInfoResp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.JsonElement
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
class MineRepository(
    val service: MineService,
) {
    fun login(
        username: String,
        password: String,
    ): Flow<MangaXResultResp<JsonElement>> {
        val salt = Random.nextInt(10000).toString()
        val encodePwd = Base64.encode("$password-$salt".toByteArray(), Base64.DEFAULT).decodeToString()
        return service
            .login(username, encodePwd, salt)
            .onEach { value ->
                if (value.mCode != 200) {
                    return@onEach
                }
                val resp = toTypeEntity<MineLoginResultsOkResp>(value.mResults) ?: return@onEach
                val accountEntity =
                    MangaXMineAccountEntity(
                        mUsername = resp.mUsername ?: "null",
                        mPassword = null,
                        mNickname = resp.mNickname ?: "null",
                        mGender = null,
                        mIcon = resp.mIconUrl,
                        mToken = resp.mToken ?: "null",
                        mCreateDate = resp.mDatetimeCreated ?: "null",
                    )
                appMangaXDatabase.mMineDao.upSertAccount(accountEntity.forStorage())
                DataStoreAgent.DATA_USER.asyncEncode(toJson(accountEntity))
            }.flowOn(Dispatchers.IO)
    }

    /**
     * 用户信息。
     *
     * 除了性别，这里也把头像与昵称写回本地：登录响应里的 avatar 可能为空（用户后来在别的端
     * 设过头像），而头像是登录后才唯一一次有机会刷新的地方，不在这里更新就永远停在旧值。
     * 空值不覆盖已有值，避免接口少发字段时把本地头像清掉。
     */
    fun getAccountUpdateInfo(): Flow<MangaXResultResp<MineUpdateInfoResp>> {
        return service
            .getUserUpdateInfo()
            .onEach { resp ->
                if (resp.mCode != 200) return@onEach
                val info = resp.mResults.mInfo ?: return@onEach
                val current =
                    appMangaXDatabase.mMineDao
                        .findAccount(MangaXPreferencesConfig.mCopyName) ?: return@onEach
                appMangaXDatabase.mMineDao.updateAccount(
                    current.copy(
                        mGender = info.mGender?.mDisplay.orEmpty(),
                        mIcon = info.mIconUrl.takeIf { it.isNotBlank() } ?: current.mIcon,
                        mNickname = info.mNickname.takeIf { it.isNotBlank() } ?: current.mNickname,
                    ),
                )
            }.flowOn(Dispatchers.IO)
    }

    fun getUserInfo() = service.getUserInfo().flowOn(Dispatchers.IO)

    fun reg(
        username: String,
        password: String,
    ): Flow<MangaXResultResp<JsonElement>> = service.reg(username, password).flowOn(Dispatchers.IO)

    fun updateInfo(
        nickname: String?,
        avatar: String?,
        gender: Int?,
    ): Flow<MangaXNullableResultResp<JsonElement?>> =
        service
            .updateInfo(nickname, avatar, gender)
            .flowOn(Dispatchers.IO)

    fun uploadIcon(file: File): Flow<MangaXResultResp<JsonElement>> {
        return service
            .uploadIcon(file.name, file.asMultipartBodyPart("files"))
            .onEach { resp ->
                if (resp.mCode != 200) return@onEach
                appMangaXDatabase.mMineDao.updateAccount(
                    (appMangaXDatabase.mMineDao.findAccount(MangaXPreferencesConfig.mCopyName) ?: return@onEach).copy(
                        mIcon = resp.mResults.toString(),
                    ),
                )
            }.flowOn(Dispatchers.IO)
    }
}
