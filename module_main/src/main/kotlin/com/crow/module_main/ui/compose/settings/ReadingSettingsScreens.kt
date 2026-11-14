package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig

/**
 * 漫画阅读设置。
 *
 * 「分辨率」原本挂在设置的根页，实际只影响漫画图片的请求尺寸，所以收进漫画目录；
 * 小说目前没有可调项，页面先留空壳，避免以后加设置时再改导航。
 */
@Composable
fun ComicSettingsScreen(
    onBack: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
) {
    var resolution by remember { mutableIntStateOf(MangaXPreferencesConfig.mResolution) }
    val options = listOf("800", "1200", "1500")

    SettingPageScaffold(title = "漫画", onBack = onBack, embedded = embedded) {
        SettingSectionTitle("图片")
        SettingSelectRow(
            title = "分辨率",
            value = "$resolution",
            options = options,
            onSelect = { index ->
                resolution = options[index].toInt()
                MangaXPreferencesConfig.saveResolution(resolution)
            },
        )
    }
}

/** 小说阅读设置：暂无设置项 */
@Composable
fun NovelSettingsScreen(
    onBack: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
) {
    SettingPageScaffold(title = "轻小说", onBack = onBack, embedded = embedded) {
        SettingSectionTitle("阅读")
        Text(
            text = "暂无设置项",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}