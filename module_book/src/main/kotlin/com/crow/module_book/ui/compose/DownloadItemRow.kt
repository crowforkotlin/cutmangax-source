package com.crow.module_book.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Surface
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
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.DownloadWait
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

    /** 已入列等待信号量调度 */
    data object Queued : DownloadItemState

    /** 正在下载：0f..1f，null 表示进度未知（转圈），点击可暂停 */
    data class Downloading(
        val fraction: Float?,
    ) : DownloadItemState

    /** 已暂停：保留分片状态，右侧显示继续按钮 */
    data class Paused(
        val fraction: Float?,
    ) : DownloadItemState

    /** 下载失败：展示简短失败原因，右侧显示重试按钮 */
    data class Failed(
        val reason: String,
    ) : DownloadItemState
}

/**
 * 下载页的一行：标题 + 副标题 + 右侧操作区。
 *
 * 点击规则（漫画与小说一致）：
 * - 未缓存：点整行或勾选框 = 勾选/取消；
 * - 已缓存：点整行 = [onOpen]（有离线内容就打开阅读器），**绝不会因为点到这一行而删除**；
 * - 等待/下载/暂停/失败：由右侧按钮或整行直接切换暂停/继续/重试，不改原勾选语义；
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
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    onRetry: () -> Unit = {},
    showDivider: Boolean = true,
) {
    val downloaded = state is DownloadItemState.Downloaded
    val isFailed = state is DownloadItemState.Failed
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable {
                    when (state) {
                        DownloadItemState.Downloaded -> onOpen()
                        DownloadItemState.Queued, is DownloadItemState.Downloading -> onPause()
                        is DownloadItemState.Paused -> onResume()
                        is DownloadItemState.Failed -> onRetry()
                        DownloadItemState.Idle, DownloadItemState.Selected -> onToggle()
                    }
                }.padding(vertical = dimensionResource(baseR.dimen.base_dp10)),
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
                color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 右侧固定高度操作位：文本操作按钮与 40dp 勾选框保持对齐，不再被 40dp 裁断中文按钮文案
        Box(
            modifier = Modifier.padding(start = dimensionResource(baseR.dimen.base_dp8)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state is DownloadItemState.Downloading -> {
                    val fraction = state.fraction
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clickable(onClick = onPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (fraction == null) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else {
                            CircularProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                state is DownloadItemState.Queued ->
                    TextButton(
                        onClick = onPause,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.book_download_pause),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                state is DownloadItemState.Paused ->
                    TextButton(
                        onClick = onResume,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.book_download_resume),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                state is DownloadItemState.Failed ->
                    TextButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.book_download_retry),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                downloaded && showDelete ->
                    TextButton(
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

                else ->
                    Checkbox(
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

/** 将全局队列条目与本地磁盘状态映射为统一的 [DownloadItemState]，避免漫画与小说页各自维护分支。 */
fun resolveDownloadItemState(
    queueItem: DownloadQueueItem?,
    existing: Boolean,
    selected: Boolean,
): DownloadItemState =
    when {
        existing -> DownloadItemState.Downloaded
        queueItem?.status == DownloadStatus.QUEUED -> DownloadItemState.Queued
        queueItem?.status == DownloadStatus.RUNNING -> DownloadItemState.Downloading(queueItem.fraction)
        queueItem?.status == DownloadStatus.PAUSED -> DownloadItemState.Paused(queueItem.fraction)
        queueItem?.status == DownloadStatus.FAILED -> DownloadItemState.Failed(queueItem.error.orEmpty())
        selected -> DownloadItemState.Selected
        else -> DownloadItemState.Idle
    }

/** 选章/选卷页顶部单书队列控制条：仅当前作品存在活动/暂停/失败任务时显示。 */
@Composable
fun BookQueueControlBar(
    activeCount: Int,
    pausedCount: Int,
    failedCount: Int,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (activeCount == 0 && pausedCount == 0 && failedCount == 0) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = dimensionResource(baseR.dimen.base_dp10),
                        vertical = 4.dp,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.book_download_active_banner, activeCount + pausedCount, failedCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (activeCount > 0) {
                TextButton(onClick = onPauseAll, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(text = stringResource(R.string.book_download_pause_all), style = MaterialTheme.typography.labelMedium)
                }
            } else if (pausedCount > 0) {
                TextButton(onClick = onResumeAll, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(text = stringResource(R.string.book_download_resume_all), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (failedCount > 0) {
                TextButton(onClick = onRetryFailed, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(
                        text = stringResource(R.string.book_download_retry_failed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
internal fun queuedStatus(item: DownloadQueueItem?): String =
    when (item?.waitFor) {
        DownloadWait.WIFI -> stringResource(R.string.book_download_wait_wifi)
        DownloadWait.OFFLINE -> stringResource(R.string.book_download_wait_network)
        null -> stringResource(R.string.book_download_queued)
    }
