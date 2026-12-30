package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.ui.helper.ReadingPeriod
import com.crow.module_book.ui.helper.ReadingPeriods
import com.crow.module_book.ui.helper.ReadingStatistics
import com.crow.module_main.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 阅读统计对话框的互斥状态：加载、空数据、失败与已加载。 */
private sealed class ReadingStatisticsState {
    object Loading : ReadingStatisticsState()

    object Empty : ReadingStatisticsState()

    object Failed : ReadingStatisticsState()

    data class Loaded(
        val periods: ReadingPeriods,
    ) : ReadingStatisticsState()
}

/**
 * 当前账号的本机阅读统计对话框。
 *
 * 仅在点击入口后进入组合并读取一次，网络与数据库读取都在 IO 上完成；
 * 账号变更会重建状态并取消旧协程，返回后再次核对当前账号，避免展示旧账号数据。
 */
@Composable
internal fun ReadingStatisticsDialog(
    account: String,
    onDismiss: () -> Unit,
) {
    var attempt by remember(account) { mutableStateOf(0) }
    var state by remember(account) { mutableStateOf<ReadingStatisticsState>(ReadingStatisticsState.Loading) }

    LaunchedEffect(account, attempt) {
        state = ReadingStatisticsState.Loading
        val requestAccount = account
        // 账号已切换时不发起读取，也不沿用上一账号的界面状态
        if (requestAccount != MangaXPreferencesConfig.mCopyName) return@LaunchedEffect
        val periods =
            try {
                // 契约是同步读取，统一放到 IO，一次读取只占一个 IO 上下文
                withContext(Dispatchers.IO) {
                    ReadingStatistics.read(requestAccount)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        // 同步读取期间账号可能已变化，提交界面前再做一次归属校验
        if (requestAccount != MangaXPreferencesConfig.mCopyName) return@LaunchedEffect
        state =
            when {
                periods == null -> ReadingStatisticsState.Failed
                periods.isEmpty() -> ReadingStatisticsState.Empty
                else -> ReadingStatisticsState.Loaded(periods)
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                // 复用入口文案作为标题，避免维护重复的标题资源
                text = stringResource(R.string.main_history_stats_entry),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            // 正文独立滚动：大字号或窄屏时标题与关闭按钮固定，统计内容和说明可完整浏览
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (val current = state) {
                    ReadingStatisticsState.Loading -> ReadingStatisticsLoading()
                    ReadingStatisticsState.Empty ->
                        ReadingStatisticsMessage(
                            title = stringResource(R.string.main_history_stats_empty),
                            hint = stringResource(R.string.main_history_stats_empty_hint),
                        )
                    ReadingStatisticsState.Failed ->
                        ReadingStatisticsFailed(onRetry = { attempt += 1 })
                    is ReadingStatisticsState.Loaded ->
                        ReadingStatisticsContent(periods = current.periods)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ReadingStatisticsNotes()
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.main_history_stats_close))
            }
        },
    )
}

/** 三个周期共用一个紧凑主题区块，减少重复卡片与留白占用。 */
@Composable
private fun ReadingStatisticsContent(periods: ReadingPeriods) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Column(
            modifier =
                Modifier.padding(
                    horizontal = 12.dp,
                    vertical = 10.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReadingPeriodRow(
                label = stringResource(R.string.main_history_stats_week),
                period = periods.week,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadingPeriodRow(
                label = stringResource(R.string.main_history_stats_month),
                period = periods.month,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ReadingPeriodRow(
                label = stringResource(R.string.main_history_stats_year),
                period = periods.year,
            )
        }
    }
}

/** 单行展示周期与时长，下一行用短文案合并天数与章节数，避免重复长标签。 */
@Composable
private fun ReadingPeriodRow(
    label: String,
    period: ReadingPeriod,
) {
    val duration = formatReadingDuration(period.elapsedMs)
    val periodStyle =
        SpanStyle(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            fontSize = MaterialTheme.typography.labelLarge.fontSize,
        )
    val durationStyle = SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    Column(
        // 合并子节点，让读屏把周期、时长与下一行汇总作为一组连续朗读
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            // 周期与时长放在同一段可换行文本中，窄屏或大字号时自然折行而不横向挤压
            text =
                buildAnnotatedString {
                    withStyle(periodStyle) { append(label) }
                    append("  ")
                    withStyle(durationStyle) { append(duration) }
                },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text =
                stringResource(
                    R.string.main_history_stats_summary,
                    period.readingDays.coerceAtLeast(0),
                    period.dailySections.coerceAtLeast(0),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReadingStatisticsLoading() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp))
        Text(
            text = stringResource(R.string.main_history_stats_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReadingStatisticsMessage(
    title: String,
    hint: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReadingStatisticsFailed(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ReadingStatisticsMessage(
            title = stringResource(R.string.main_history_stats_failed),
            hint = stringResource(R.string.main_history_stats_failed_hint),
        )
        TextButton(onClick = onRetry) {
            Text(text = stringResource(R.string.main_history_stats_retry))
        }
    }
}

@Composable
private fun ReadingStatisticsNotes() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.main_history_stats_notes_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.main_history_stats_notes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 把毫秒累计格式化为简洁时长，负数按 0 处理；单位文案随语言资源切换。 */
@Composable
private fun formatReadingDuration(elapsedMs: Long): String {
    val totalSeconds = elapsedMs.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L && minutes > 0L ->
            stringResource(
                R.string.main_history_stats_duration_hours_minutes,
                hours,
                minutes,
            )
        hours > 0L -> stringResource(R.string.main_history_stats_duration_hours, hours)
        minutes > 0L -> stringResource(R.string.main_history_stats_duration_minutes, minutes)
        else -> stringResource(R.string.main_history_stats_duration_seconds, seconds)
    }
}

/** 三个周期都没有有效累计时展示空态，避免只显示一排 0。 */
internal fun ReadingPeriods.isEmpty(): Boolean = week.isEmpty() && month.isEmpty() && year.isEmpty()

private fun ReadingPeriod.isEmpty(): Boolean = elapsedMs <= 0L && readingDays <= 0 && dailySections <= 0
