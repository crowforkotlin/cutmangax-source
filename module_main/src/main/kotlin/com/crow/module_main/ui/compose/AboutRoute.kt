@file:Suppress("FunctionName")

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
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.getCurrentVersionName
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.module_main.R
import com.crow.module_main.model.config.GroupLink
import com.crow.module_main.model.config.resolveAboutGroup
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.viewmodel.MainViewModel
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR

/**
 * 关于页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：本包还有版本历史 / 样式两个 Route 各需要一个 `BASE`，
 * Kotlin 不允许同一包里出现多个同名顶层 `const val`。
 */
object AboutRouteNav {
    const val BASE = "settings/about"
}

/**
 * 关于页的 Compose Route。
 *
 * 宿主负责取版本号、解码三段静态说明，并通过 [MainViewModel] 拉取签名加密的 `group.json` 动态更新交流群入口；
 * 远程配置未返回或验签解密失败时静默回退本地字符串资源，渲染全在 [AboutScreen]。
 */
@Composable
fun AboutRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: MainViewModel = koinViewModel()

    var remoteGroup by remember { mutableStateOf<GroupLink?>(null) }

    // 版本号形如 1.0.0_debug，页面只显示下划线前的版本部分
    val versionName = remember { getCurrentVersionName().split("_")[0] }
    // 文案用 base64 存着，避免直接以明文出现在源码里被简单检索命中
    val paragraphs =
        remember {
            listOf(
                // 电子邮箱：unknownrealize@proton.me
                "4qaBIOeUteWtkOmCrueuse+8mnVua25vd25yZWFsaXplQHByb3Rvbi5tZQ==".base64DecodeToString(),
                // 如有Bug请电邮联系，感谢各位以来的长期支持！
                "4qaBIOWmguaciUJ1Z+ivt+eUtemCruiBlOezu++8jOaEn+iwouWQhOS9jeS7peadpeeahOmVv+acn+aUr+aMge+8gQ".base64DecodeToString(),
                // CutmangaX是三方拷贝漫画、热辣漫画阅读及番剧预览的客户端，数据均来自网络！
                "4qaBIEN1dG1hbmdhWOaYr+S4ieaWueaLt+i0nea8q+eUu+OAgeeDrei+o+a8q+eUu+mYheivu+WPiueVquWJp+mihOiniOeahOWuouaIt+err++8jOaVsOaNruWdh+adpeiHque9kee7nO+8gQ=="
                    .base64DecodeToString(),
            )
        }

    val defaultGroupTitle = context.getString(R.string.main_about_crow_cmmunication)
    val defaultGroupValue = context.getString(R.string.main_about_group)
    val defaultGroupUrl = context.getString(R.string.main_about_group_url)

    val resolvedGroup =
        remember(
            remoteGroup,
            defaultGroupTitle,
            defaultGroupValue,
            defaultGroupUrl,
        ) {
            resolveAboutGroup(
                remote = remoteGroup,
                defaultGroupTitle = defaultGroupTitle,
                defaultGroupValue = defaultGroupValue,
                defaultGroupUrl = defaultGroupUrl,
            )
        }

    val state =
        remember(versionName, paragraphs, resolvedGroup) {
            AboutUiState(
                versionName = versionName,
                paragraphs = paragraphs,
                groupTitle = resolvedGroup.groupTitle,
                groupValue = resolvedGroup.groupValue,
            )
        }

    LaunchedEffect(vm) {
        vm.output { intent ->
            if (intent !is AppIntent.GetGroup) return@output
            // 离线或验签失败时保留内置默认值即可，进关于页不弹错误提示打断浏览
            intent.mViewState.doOnSuccess {
                remoteGroup = intent.resp
            }
        }
    }

    LaunchedEffect(vm) {
        vm.input(AppIntent.GetGroup())
    }

    fun copyGroupText(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            toast(context.getString(UiR.string.base_ui_no_clipboard))
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("QQGroup", text))
        successFeedback(context.getString(UiR.string.base_ui_copied, text))
    }

    fun openExternalUrl(
        url: String,
        onFailure: () -> Unit,
    ) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        // 宿主 Context 未必是 Activity：非 Activity 启动 Activity 必须带 NEW_TASK
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { onFailure() }
    }

    fun handleGroupClick() {
        val url = resolvedGroup.groupUrl
        if (url != null) {
            // 设备未安装可处理该链接的应用时退回复制群号，保证用户仍能手动搜群
            openExternalUrl(url) { copyGroupText(resolvedGroup.groupCopyText) }
        } else {
            copyGroupText(resolvedGroup.groupCopyText)
        }
    }

    AboutScreen(
        state = state,
        onBack = onBack,
        onClickGroup = { handleGroupClick() },
        onLongClickGroup = { copyGroupText(resolvedGroup.groupCopyText) },
    )
}
