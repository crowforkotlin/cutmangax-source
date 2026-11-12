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
import com.crow.module_main.ui.compose.settings.ComicSettingsScreen
import com.crow.module_main.ui.compose.settings.NovelSettingsScreen

/** 漫画阅读设置（Compose 版） */
class ComicSettingsComposeFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    ComicSettingsScreen(onBack = { navigateBack() })
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        immersionPadding(view)
    }
}

/** 小说阅读设置（Compose 版） */
class NovelSettingsComposeFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    NovelSettingsScreen(onBack = { navigateBack() })
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        immersionPadding(view)
    }
}