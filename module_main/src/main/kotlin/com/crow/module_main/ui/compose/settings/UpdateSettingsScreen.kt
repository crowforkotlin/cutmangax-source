package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 软件更新页。
 *
 * 「检查更新」和「版本历史」原本是根页上的两个独立条目：一个是动作、一个是独立页面，
 * 摆在同一层里读者要判断"这两个有什么区别"。合成一页之后，前者是"看看有没有新版"，
 * 后者是"这个版本改了什么"，顺序也符合先检查、再回看的习惯。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSettingsScreen(
    embedded: Boolean = false,
    onBack: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onOpenUpdateHistory: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!embedded) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = SettingsTab.UPDATE.mTitle,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                },
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                ) {
                    UpdateRows(onCheckUpdate, onOpenUpdateHistory)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                UpdateRows(onCheckUpdate, onOpenUpdateHistory)
            }
        }
    }
}

@Composable
private fun UpdateRows(onCheckUpdate: () -> Unit, onOpenUpdateHistory: () -> Unit) {
    SettingRow(
        title = "检查更新",
        description = "向服务器确认是否有新版本",
        onClick = onCheckUpdate,
    )
    SettingRow(
        title = "版本历史",
        description = "查看每个版本改了什么",
        onClick = onOpenUpdateHistory,
    )
}
