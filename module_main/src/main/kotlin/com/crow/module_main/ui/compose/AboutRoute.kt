package com.crow.module_main.ui.compose

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.getCurrentVersionName
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.module_main.R
import com.crow.module_main.model.config.GroupLink
import com.crow.module_main.model.config.resolveAboutGroup
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.viewmodel.MainViewModel
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR

@Composable
internal fun AboutRoute(onOpenUpdateHistory: () -> Unit) {
    val context = LocalContext.current
    // 设置与关于共用导航栈条目，独立的事件通道避免更新检查与群信息相互消费。
    val vm: MainViewModel = koinViewModel(key = "settings-about")
    var remoteGroup by remember { mutableStateOf<GroupLink?>(null) }
    val versionName = remember { getCurrentVersionName().substringBefore('_') }
    val email =
        remember { "4qaBIOeUteWtkOmCrueuse+8mnVua25vd25yZWFsaXplQHByb3Rvbi5tZQ==".base64DecodeToString().substringAfter('：').trim() }
    val group =
        resolveAboutGroup(
            remote = remoteGroup,
            defaultGroupTitle = stringResource(R.string.main_about_crow_cmmunication),
            defaultGroupValue = stringResource(R.string.main_about_group),
            defaultGroupUrl = stringResource(R.string.main_about_group_url),
        )

    LaunchedEffect(vm) {
        vm.input(AppIntent.GetGroup())
        vm.output { intent ->
            if (intent is AppIntent.GetGroup) {
                intent.mViewState.doOnSuccess { remoteGroup = intent.resp }
            }
        }
    }

    fun copy(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            toast(context.getString(UiR.string.base_ui_no_clipboard))
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.main_about), text))
        successFeedback(context.getString(UiR.string.base_ui_copied, text))
    }

    fun open(
        url: String?,
        fallback: String,
        action: String = Intent.ACTION_VIEW,
    ) {
        if (url == null) return copy(fallback)
        val intent = Intent(action, Uri.parse(url))
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { copy(fallback) }
    }

    val project = MangaXStrings.URL.Project
    AboutScreen(
        versionName = versionName,
        project = project,
        email = email,
        group = group,
        onProject = { open(project, project) },
        onEmail = { open("mailto:$email", email, Intent.ACTION_SENDTO) },
        onGroup = { open(group.groupUrl, group.groupCopyText) },
        onCopy = ::copy,
        onOpenUpdateHistory = onOpenUpdateHistory,
    )
}
