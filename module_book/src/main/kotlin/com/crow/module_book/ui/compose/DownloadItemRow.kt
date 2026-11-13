package com.crow.module_book.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import com.crow.base.R as baseR

/**
 * 下载页的条目状态。
 *
 * 漫画按「话」下载、小说按「卷」下载，但两边右侧那块 40dp 的位置表达的是同一件事，
 * 所以抽成同一个状态枚举，两个页面用同一个 [DownloadItemRow] 渲染。
 */
sealed interface DownloadItemState {
    /** 未缓存且未勾选 */
    data object Idle : DownloadItemState

    /** 未缓存、已勾选 */
    data object Selected : DownloadItemState

    /** 已在磁盘上：右侧显示灰色固定打勾（不可点） */
    data object Downloaded : DownloadItemState

    /** 正在下载：0f..1f，null 表示进度未知（转圈） */
    data class Downloading(val fraction: Float?) : DownloadItemState
}

/**
 * 下载页的一行：标题 + 副标题 + 右侧 40dp 状态位。
 *
 * 点击规则（漫画与小说一致）：
 * - 未缓存：点整行或勾选框 = 勾选/取消；
 * - 已缓存：点整行 = [onOpen]（有离线内容就打开阅读器），**绝不会因为点到这一行而删除**；
 * - 删除只由「已缓存」视图里的删除按钮触发（[showDelete]）。
 */
@Composable
fun DownloadItemRow(
    title: String,
    subtitle: String,
    state: DownloadItemState,
    showDelete: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit = {},
    onDelete: () -> Unit = {},
    showDivider: Boolean = true,
) {
    val downloaded = state is DownloadItemState.Downloaded
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (downloaded) onOpen() else onToggle()
            }
            .padding(vertical = dimensionResource(baseR.dimen.base_dp10)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 固定的 40dp 方块：勾选框 / 灰色打勾 / 删除按钮 / 进度圈都占同一块地方
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state is DownloadItemState.Downloading -> {
                    val fraction = state.fraction
                    if (fraction == null) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        CircularProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                downloaded && showDelete -> TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp),
                ) {
                    Text(
                        text = stringResource(R.string.book_download_delete),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                downloaded -> Checkbox(checked = true, onCheckedChange = null, enabled = false)

                else -> Checkbox(
                    checked = state is DownloadItemState.Selected,
                    onCheckedChange = { onToggle() },
                )
            }
        }
    }
    if (showDivider) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
