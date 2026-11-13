package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings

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

    val options = listOf(
        "自动分配（推荐）" to "dynamic",
        "国内线路" to "0",
        "海外线路" to "1",
    )

    SettingPageScaffold(title = "代理设置", onBack = onBack, embedded = embedded) {
        SettingSectionTitle("线路")
        options.forEach { (label, key) ->
            val selected = if (key == "dynamic") dynamicRoute else !dynamicRoute && route == key
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, onClick = {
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
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        SettingSectionTitle("自定义 API")
        SettingSwitchRow(
            title = "启用自定义 API 密钥",
            description = "密钥长度至少 20 位",
            checked = proxyEnabled,
            onCheckedChange = {
                proxyEnabled = it
                MangaXPreferencesConfig.saveApiProxyEnable(it)
            },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = secret,
                onValueChange = {
                    secret = it
                    if (it.length >= 20) MangaXPreferencesConfig.saveApiSecret(it)
                },
                label = { Text("API 密钥") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SettingSectionTitle("当前地址")
        Text(
            text = MangaXStrings.URL.CopyManga,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
