package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.SettingDivider
import com.crow.module_main.R as MainR

/**
 * 各设置页末尾共用的「恢复本页默认设置」入口。
 *
 * 点击后先弹二次确认：取消只关闭弹窗、不触发 [onReset]；确认后才调用 [onReset]。
 * 文案说明只重置当前页并保留其它数据，使用主题配色与字符串资源，
 * 在宽屏内嵌、深浅主题和中英文环境下表现一致。
 */
@Composable
fun ResetSettingsRow(
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showConfirm by remember { mutableStateOf(false) }

    SettingDivider()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = SettingsRowMinHeight)
                .clickable(role = Role.Button) { showConfirm = true }
                .padding(horizontal = 24.dp, vertical = 17.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(MainR.string.reset_settings_entry),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = {
                Text(
                    text = stringResource(MainR.string.reset_settings_dialog_title),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = stringResource(MainR.string.reset_settings_dialog_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirm = false
                        onReset()
                    },
                ) {
                    Text(
                        text = stringResource(MainR.string.reset_settings_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(stringResource(MainR.string.reset_settings_cancel))
                }
            },
        )
    }
}
