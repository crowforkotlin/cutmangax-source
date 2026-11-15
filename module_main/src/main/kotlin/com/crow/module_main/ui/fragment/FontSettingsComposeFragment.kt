package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.toast
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.ui.compose.settings.SettingsDetailActions
import com.crow.module_main.ui.compose.settings.SettingsDetailContent
import com.crow.module_main.ui.compose.settings.SettingsTab

/**
 * 字体（Compose 版）。
 *
 * 页面内容与宽屏双栏右栏里渲染的是同一份 [SettingsDetailContent]；
 * 这里只补窄屏需要的宿主能力：返回导航、下载失败提示、以及换字体后的重建。
 * Compose 页面取字体走 MangaXTheme 的 Typography，选完即刻重组；
 * 重建是为了让 View 侧的 TextView 也重新套一次字体 —— Factory2 只在控件构造时生效。
 */
class FontSettingsComposeFragment : Fragment(), SettingsDetailActions {

    override fun restartApp() {
        requireActivity().recreate()
    }

    override fun notify(message: String) {
        toast(message)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    SettingsDetailContent(
                        tab = SettingsTab.FONT,
                        actions = this@FontSettingsComposeFragment,
                        onBack = { goBack() },
                    )
                }
            }
        }
        return composeView
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        immersionPadding(view)
    }

    private fun goBack() {
        navigateBack()
    }
}