package com.crow.module_main.ui.fragment

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.getCurrentVersionName
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.toast
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.R
import com.crow.module_main.ui.compose.AboutScreen
import com.crow.module_main.ui.compose.AboutUiState

/**
 * 关于页宿主。
 *
 * 页面内容是纯静态的：解码后的三段说明、版本号、两个可点项（QQ 群、Telegram）。
 * 因此这里不持有 Compose 状态，直接把常量交给 [AboutScreen] 渲染。
 *
 * 旧实现里的 ObjectAnimator / TransitionManager 已由 Compose 动画取代，
 * 详见 [AboutScreen] 的说明。
 */
class AboutFragment : Fragment() {

    /**
     * 页面内容。
     *
     * 文案用 base64 存着，是为了避免直接以明文出现在源码里被简单 grep 到；
     * 解码放在宿主完成，Compose 层只拿到最终字符串。
     */
    private val mUiState: AboutUiState by lazy {
        AboutUiState(
            // 版本号形如 1.0.0_debug，页面只显示点号前的版本部分
            versionName = getCurrentVersionName().split("_")[0],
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

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    AboutScreen(
                        state = mUiState,
                        onBack = ::back,
                        onCopyGroup = ::copyGroupNumber,
                        onOpenTelegram = ::openTelegram,
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 顶栏要让开状态栏，底部的版本号要让开导航栏
        immersionPadding(view)
    }

    private fun back() {
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    /**
     * 复制群号。
     *
     * 群号在界面上是静态文本，手机上没法选中复制，只能点一下整行拷走。
     */
    private fun copyGroupNumber() {
        val group = getString(R.string.main_about_group)
        val clipboard = requireContext().getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("QQGroup", group))
        toast("已复制：$group")
    }

    /**
     * 打开 Telegram 群。
     *
     * 设备上没装 Telegram 时 ACTION_VIEW 会抛 ActivityNotFoundException，
     * 不能让它把页面带崩，只提示一下。
     */
    private fun openTelegram() {
        val url = getString(R.string.main_about_tg_gropu)
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            toast("没有可打开该链接的应用")
        }
    }
}
