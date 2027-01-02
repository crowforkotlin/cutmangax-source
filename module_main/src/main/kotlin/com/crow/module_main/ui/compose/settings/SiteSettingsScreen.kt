package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

@Composable
fun SiteSettingsScreen(
    onBack: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
    /**
     * 选中「自动分配」后由宿主通知全局 VM 重新取站点。
     *
     * 动态节点的地址是远程配置算出来的，本页拿不到也不该自己发请求；
     * 不发这一步，用户切到自动分配后地址仍是旧的，要等重启才生效。
     */
    onDynamicSiteSelected: () -> Unit = {},
) {
    var dynamicSite by remember { mutableStateOf(MangaXPreferencesConfig.mDynamicSite) }
    var current by remember { mutableStateOf(MangaXStrings.URL.CopyManga) }
    var currentDetail by remember { mutableStateOf(MangaXStrings.URL.copyDetailHost()) }

    val statics =
        listOf(
            MangaXStrings.URL.CopyManga01 to uiString(UiR.string.base_ui_server_num, 1),
            MangaXStrings.URL.CopyManga02 to uiString(UiR.string.base_ui_server_num, 2),
            MangaXStrings.URL.CopyManga03 to uiString(UiR.string.base_ui_server_num, 3),
            MangaXStrings.URL.CopyManga04 to uiString(UiR.string.base_ui_server_num, 4),
            MangaXStrings.URL.CopyManga05 to uiString(UiR.string.base_ui_server_num, 5),
        )

    /** 详情组候选：列表标签只显示主机名，值即主机名。 */
    val details = MangaXStrings.URL.CANDIDATE_COPY_DETAIL_HOSTS

    SettingPageScaffold(title = uiString(SettingsTab.SITE.titleRes), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(uiString(UiR.string.base_ui_server_source))

        SettingRadioRow(
            title = uiString(UiR.string.base_ui_auto),
            selected = dynamicSite,
            description = uiString(UiR.string.base_ui_server_hint),
        ) {
            dynamicSite = true
            MangaXPreferencesConfig.saveDynamicSite(true)
            onDynamicSiteSelected()
        }

        statics.forEach { (host, label) ->
            SettingRadioRow(title = label, selected = !dynamicSite && current.contains(host), description = host) {
                dynamicSite = false
                MangaXPreferencesConfig.saveDynamicSite(false)
                MangaXStrings.URL.setCopyMangaUrl(host)
                MangaXPreferencesConfig.saveCopyMangaSite(MangaXStrings.URL.CopyManga)
                current = MangaXStrings.URL.CopyManga
            }
        }
        SettingSectionTitle(uiString(UiR.string.base_ui_server_current))
        Text(
            text = current,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = SettingsCompactPadding),
        )

        // 详情组与列表是两套后端：详情、章节表、章节图片只有 mapi.* 提供，
        // 列表主机上这些路径会返回空 results。这里单列出来，用户遇到的"详情页空白"
        // 多半就是这一组主机不可达，换一个即可。
        SettingSectionTitle(uiString(UiR.string.base_ui_server_detail))
        details.forEach { host ->
            SettingRadioRow(title = host, selected = host.equals(currentDetail, ignoreCase = true)) {
                MangaXStrings.URL.setCopyDetailUrl(host)
                currentDetail = MangaXStrings.URL.copyDetailHost()
            }
        }
    }
}
