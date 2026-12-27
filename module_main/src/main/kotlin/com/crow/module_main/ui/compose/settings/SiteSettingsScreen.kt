package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 站点设置（Compose 版）。
 *
 * 动态站点列表需要联网获取（远程配置下发镜像），本阶段先保留：
 * - 动态 / 静态 切换
 * - 两个已知的静态主机
 * 远程镜像列表的加载仍走旧的 ViewModel 链路，下一阶段接进来。
 */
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

    SettingPageScaffold(title = uiString(UiR.string.base_ui_server_title), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(uiString(UiR.string.base_ui_server_source))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = dynamicSite, role = Role.RadioButton, onClick = {
                        dynamicSite = true
                        MangaXPreferencesConfig.saveDynamicSite(true)
                        onDynamicSiteSelected()
                    })
                    .padding(horizontal = 24.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = dynamicSite, onClick = null)
            Column(Modifier.padding(start = 8.dp)) {
                Text(
                    text = uiString(UiR.string.base_ui_auto),
                    style = MaterialTheme.typography.bodyLarge,
                    color =
                        if (dynamicSite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
                Text(
                    text = uiString(UiR.string.base_ui_server_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        statics.forEach { (host, label) ->
            val selected = !dynamicSite && current.contains(host)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = {
                            dynamicSite = false
                            MangaXPreferencesConfig.saveDynamicSite(false)
                            MangaXStrings.URL.setCopyMangaUrl(host)
                            MangaXPreferencesConfig.saveCopyMangaSite(MangaXStrings.URL.CopyManga)
                            current = MangaXStrings.URL.CopyManga
                        })
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color =
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                    Text(
                        text = host,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        SettingSectionTitle(uiString(UiR.string.base_ui_server_current))
        Text(
            text = current,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )

        // 详情组与列表是两套后端：详情、章节表、章节图片只有 mapi.* 提供，
        // 列表主机上这些路径会返回空 results。这里单列出来，用户遇到的"详情页空白"
        // 多半就是这一组主机不可达，换一个即可。
        SettingSectionTitle(uiString(UiR.string.base_ui_server_detail))
        details.forEach { host ->
            val selected = host.equals(currentDetail, ignoreCase = true)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = {
                            MangaXStrings.URL.setCopyDetailUrl(host)
                            currentDetail = MangaXStrings.URL.copyDetailHost()
                        })
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    text = host,
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
            }
        }
    }
}
