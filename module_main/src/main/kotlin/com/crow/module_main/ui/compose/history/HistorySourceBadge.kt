package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 历史卡片来源角标。
 *
 * 本机与云端记录共用同一视觉层级：复用主题主色与 labelSmall 字号，
 * 限制单行且不注册点击，避免增加卡片行数或挤占标题与删除按钮的空间。
 */
@Composable
internal fun HistorySourceBadge(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // 限制角标整体宽度并按需省略，避免窄屏或大字号时挤压标题与删除按钮
        modifier = Modifier.widthIn(max = 84.dp).padding(start = 4.dp),
    )
}
