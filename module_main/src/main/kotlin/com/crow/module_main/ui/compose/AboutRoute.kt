@file:Suppress("FunctionName")

package com.crow.module_main.ui.compose

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.getCurrentVersionName
import com.crow.base.tools.extensions.toast
import com.crow.module_main.R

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
 * 对应旧的 [com.crow.module_main.ui.fragment.AboutFragment]：页面内容纯静态，
 * 宿主只负责三件事——取版本号、解码三段说明、把两个可点项交给系统（剪贴板 / 浏览器）。
 * 渲染全在 [AboutScreen]。
 *
 * 与 Fragment 版的差别只在宿主形态：原来 `requireActivity().onBackPressedDispatcher`
 * 与 `requireContext()` 换成回调上抛与 `LocalContext`，行为一致。
 */
@Composable
fun AboutRoute(onBack: () -> Unit) {
    val context = LocalContext.current

    // 版本号与三段文案都是常量：remember 住，避免每次重组都重做 base64 解码
    val state = remember {
        AboutUiState(
            // 版本号形如 1.0.0_debug，页面只显示点号前的版本部分
            versionName = getCurrentVersionName().split("_")[0],
            // 文案用 base64 存着，是为了避免直接以明文出现在源码里被简单 grep 到。
            // 这三段与 AboutFragment 里的常量同源，页面迁完后 AboutFragment 可以整页删除。
            paragraphs = listOf(
                // 电子邮箱：unknownrealize@proton.me
                "4qaBIOeUteWtkOmCrueuse+8mnVua25vd25yZWFsaXplQHByb3Rvbi5tZQ==".base64DecodeToString(),
                // 如有Bug请电邮联系，感谢各位以来的长期支持！
                "4qaBIOWmguaciUJ1Z+ivt+eUtemCruiBlOezu++8jOaEn+iwouWQhOS9jeS7peadpeeahOmVv+acn+aUr+aMge+8gQ".base64DecodeToString(),
                // CutmangaX是三方拷贝漫画、热辣漫画阅读及番剧预览的客户端，数据均来自网络！
                "4qaBIEN1dG1hbmdhWOaYr+S4ieaWueaLt+i0nea8q+eUu+OAgeeDrei+o+a8q+eUu+mYheivu+WPiueVquWJp+mihOiniOeahOWuouaIt+err++8jOaVsOaNruWdh+adpeiHque9kee7nO+8gQ==".base64DecodeToString(),
            ),
        )
    }

    /**
     * 复制群号。
     *
     * 群号在界面上是静态文本，手机上没法选中复制，只能点一下整行拷走。
     */
    fun copyGroupNumber() {
        val group = context.getString(R.string.main_about_group)
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            toast("没有可用的剪贴板服务")
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("QQGroup", group))
        toast("已复制：$group")
    }

    /** 打开 Telegram 群：设备上没装 Telegram 时不让它把页面带崩，只提示一下 */
    fun openTelegram() {
        val url = context.getString(R.string.main_about_tg_gropu)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        // 宿主 Context 未必是 Activity：非 Activity 启动 Activity 必须带 NEW_TASK
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { toast("没有可打开该链接的应用") }
    }

    AboutScreen(
        state = state,
        onBack = onBack,
        onCopyGroup = { copyGroupNumber() },
        onOpenTelegram = { openTelegram() },
    )
}
