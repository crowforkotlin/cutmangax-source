package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.immersionPadding
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.ui.compose.settings.SettingsDetailActions
import com.crow.module_main.ui.compose.settings.SettingsDetailContent
import com.crow.module_main.ui.compose.settings.SettingsTab

/**
 * 主题与色彩（Compose 版）。
 *
 * 页面内容与宽屏双栏右栏里渲染的是同一份 [SettingsDetailContent]；
 * 这里只补窄屏需要的宿主能力：返回导航，以及主题色/动态色彩改动后的重建。
 * 颜色直接来自 MangaXTheme，Compose 页面重组即刻生效；
 * 重建是为了让仍依赖 XML 主题的页面一起刷新。
 */
class ThemeSettingsComposeFragment : Fragment(), SettingsDetailActions {

    override fun restartApp() {
        requireActivity().recreate()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    SettingsDetailContent(
                        tab = SettingsTab.THEME,
                        actions = this@ThemeSettingsComposeFragment,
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
