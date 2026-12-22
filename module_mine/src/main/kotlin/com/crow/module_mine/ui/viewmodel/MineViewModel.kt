package com.crow.module_mine.ui.viewmodel

import android.os.Build
import com.crow.base.application.app
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.model.resp.MineLoginResultsOkResp
import com.crow.module_mine.model.resp.MineResultErrorResp
import com.crow.module_mine.network.MineRepository
import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/java/com/crow/module_user/viewmodel
 * @Time: 2023/3/18 21:16
 * @Author: CrowForKotlin
 * @Description: UserViewModel
 * @formatter:on
 **************************/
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
            intent.copy(url = it.mResults.toString())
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
                                mUsername = mUsername ?: "null",
                                mPassword = null,
                                mNickname = mNickname ?: "null",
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

    private fun timestamp(time: String): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            OffsetDateTime
                .parse(time, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSSX"))
                .toLocalDate()
                .withDayOfMonth(1)
                .toString()
        } else {
            SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US,
            ).format(
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS", Locale.US).parse(time) ?: throw NullPointerException("parse time is null"),
            )
        }

    fun getDate(date: String) = runCatching { timestamp(date) }.getOrElse { app.getString(mangaR.string.mangax_unknow_error) }
}

internal fun validCredential(text: String): String? = text.takeIf { it.length >= 6 && ' ' !in it }
