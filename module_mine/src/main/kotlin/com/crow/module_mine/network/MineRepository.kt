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
                        mUsername = resp.mUsername,
                        mPassword = null,
                        mNickname = resp.mNickname,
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
        val owner = MangaXPreferencesConfig.mCopyName
        val revision = MangaXPreferencesConfig.copyNameRevision()
        return service
            .getUserUpdateInfo()
            .onEach { resp ->
                if (resp.mCode != 200) return@onEach
                val info = resp.mResults.mInfo ?: return@onEach
                // 退出后可在同一页重新登录，旧请求不能改写后一个会话。
                if (owner.isBlank() || owner != MangaXPreferencesConfig.mCopyName) return@onEach
                if (revision != MangaXPreferencesConfig.copyNameRevision()) return@onEach
                if (!info.mUsername.isNullOrBlank() && info.mUsername != owner) return@onEach
                val current = appMangaXDatabase.mMineDao.findAccount(owner) ?: return@onEach
                appMangaXDatabase.mMineDao.updateAccount(
                    current.copy(
                        mGender = info.mGender?.mDisplay ?: current.mGender,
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

    // 文件上传成功不代表资料修改成功，头像以随后拉取的个人资料为准。
    fun uploadIcon(file: File): Flow<MangaXResultResp<JsonElement>> =
        service.uploadIcon(file.name, file.asMultipartBodyPart("files")).flowOn(Dispatchers.IO)
}
