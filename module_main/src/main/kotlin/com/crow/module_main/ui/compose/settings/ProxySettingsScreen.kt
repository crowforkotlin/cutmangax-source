package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 代理设置（Compose 版）：线路选择 + 自定义 API 密钥。
 *
 * 这部分逻辑是纯本地配置，不依赖网络，所以可以直接搬到 Compose。
 */
@Composable
fun ProxySettingsScreen(
    onBack: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
    /**
     * 选中「自动分配（推荐）」后由宿主通知全局 VM 重新取线路请求头。
     *
     * 动态线路的 region 由远程配置下发，本页自己发请求会绕开统一的验签链路；
     * 不发这一步，切到自动分配后请求头仍是上一条线路的。
     */
    onDynamicRouteSelected: () -> Unit = {},
) {
    var dynamicRoute by remember { mutableStateOf(MangaXPreferencesConfig.mDynamicRoute) }
    var route by remember { mutableStateOf(MangaXPreferencesConfig.mCopyRoute) }
    var proxyEnabled by remember { mutableStateOf(MangaXPreferencesConfig.mApiProxyEnable) }
    var secret by remember { mutableStateOf(MangaXPreferencesConfig.mApiSecret.orEmpty()) }

    val options =
        listOf(
            uiString(UiR.string.base_ui_auto) to "dynamic",
            uiString(UiR.string.base_ui_domestic) to "0",
            uiString(UiR.string.base_ui_overseas) to "1",
        )
    SettingPageScaffold(title = uiString(UiR.string.base_ui_proxy_title), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(uiString(UiR.string.base_ui_route))
        options.forEach { (label, key) ->
            val selected = if (key == "dynamic") dynamicRoute else !dynamicRoute && route == key
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = {
                            if (key == "dynamic") {
                                dynamicRoute = true
                                MangaXPreferencesConfig.saveDynamicRoute(true)
                                onDynamicRouteSelected()
                            } else {
                                dynamicRoute = false
                                route = key
                                MangaXPreferencesConfig.saveDynamicRoute(false)
                                MangaXPreferencesConfig.saveCopyRoute(key)
                            }
                        })
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color =
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        SettingSectionTitle(uiString(UiR.string.base_ui_custom_api))
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_custom_key),
            description = uiString(UiR.string.base_ui_key_length),
            checked = proxyEnabled,
            onCheckedChange = {
                proxyEnabled = it
                MangaXPreferencesConfig.saveApiProxyEnable(it)
            },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = secret,
                onValueChange = {
                    secret = it
                    if (it.length >= 20) MangaXPreferencesConfig.saveApiSecret(it)
                },
                label = { Text(uiString(UiR.string.base_ui_api_key)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SettingSectionTitle(uiString(UiR.string.base_ui_address))
        Text(
            text = MangaXStrings.URL.CopyManga,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}
