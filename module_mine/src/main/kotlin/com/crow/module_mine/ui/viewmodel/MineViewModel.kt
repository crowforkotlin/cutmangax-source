package com.crow.module_mine.ui.viewmodel

import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.model.resp.MineLoginResultsOkResp
import com.crow.module_mine.model.resp.MineResultErrorResp
import com.crow.module_mine.network.MineRepository
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.util.Locale

class MineViewModel(
    private val repository: MineRepository,
) : BaseMviViewModel<MineIntent>() {
    override fun dispatcher(intent: MineIntent) {
        when (intent) {
            is MineIntent.Login -> doLogin(intent)
            is MineIntent.Reg -> doReg(intent)
            is MineIntent.GetAccountUpdateInfo -> getAccountUpdateInfo(intent)
            is MineIntent.GetMineInfo -> { }
            is MineIntent.UpdateInfo -> uploadInfo(intent)
            is MineIntent.UploadIcon -> uploadIcon(intent)
        }
    }

    private fun uploadIcon(intent: MineIntent.UploadIcon) {
        flowResult(intent, repository.uploadIcon(intent.file)) {
            intent.copy(url = if (it.mCode == HttpURLConnection.HTTP_OK) uploadedAvatarUrl(it.mResults) else null)
        }
    }

    private fun uploadInfo(intent: MineIntent.UpdateInfo) {
        flowResult(intent, repository.updateInfo(intent.nickname, intent.avatar, intent.gender)) {
            intent.copy(message = it.mMessage)
        }
    }

    private fun doLogin(intent: MineIntent.Login) {
        // 200代表 登录 请求成功
        flowResult(intent, repository.login(intent.username, intent.password)) { value ->
            if (value.mCode == HttpURLConnection.HTTP_OK) {
                intent.copy(
                    mineResultOkResp =
                        toTypeEntity<MineLoginResultsOkResp>(value.mResults)?.run {
                            MangaXMineAccountEntity(
                                mUsername = mUsername,
                                mPassword = null,
                                mNickname = mNickname,
                                mGender = null,
                                // 头像缺失时给 null，不能写 "null"：loadIcon 会把它拼进 URL 变成 .../null。
                                mIcon = mIconUrl?.takeIf { it.isNotBlank() },
                                mToken = mToken ?: "null",
                                mCreateDate = mDatetimeCreated ?: "null",
                            )
                        },
                )
            } else {
                intent.copy(mineResultErrorResp = (toTypeEntity<MineResultErrorResp>(value.mResults) ?: return@flowResult intent))
            }
        }
    }

    private fun doReg(intent: MineIntent.Reg) {
        flowResult(intent, repository.reg(intent.username, intent.password)) { value ->
            if (value.mCode ==
                HttpURLConnection.HTTP_OK
            ) {
                intent.copy(mineResultsResp = (toTypeEntity(value.mResults) ?: return@flowResult intent))
            } else {
                intent.copy(mineResultErrorResp = (toTypeEntity(value.mResults) ?: return@flowResult intent))
            }
        }
    }

    private fun getAccountUpdateInfo(intent: MineIntent.GetAccountUpdateInfo) {
        flowResult(intent, repository.getAccountUpdateInfo()) { value ->
            intent.copy(resp = value.mResults)
        }
    }

    // 长度不小于6且不包含空
    fun getUsername(text: String): String? = validCredential(text)

    fun getPassword(text: String): String? = validCredential(text)
}

// 注册日期取服务端当地的日历日，避免时区换算和小数秒精度造成跨日。
internal fun accountCreatedDate(raw: String): String? {
    val day = raw.trim().substringBefore('T').substringBefore(' ')
    if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(day)) return null
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    return day.takeIf { runCatching { format.parse(it) }.getOrNull() != null }
}

// 上传结果是 JSON 字符串，直接转为文本会连同引号一起传给资料接口。
internal fun uploadedAvatarUrl(result: JsonElement): String? =
    (result as? JsonPrimitive)
        ?.takeIf { it.isString }
        ?.contentOrNull
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

internal fun validCredential(text: String): String? = text.takeIf { it.length >= 6 && ' ' !in it }
