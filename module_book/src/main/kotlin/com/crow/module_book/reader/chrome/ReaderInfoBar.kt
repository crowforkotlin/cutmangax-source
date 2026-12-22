package com.crow.module_book.reader.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 阅读器信息栏。
 *
 * 贴屏幕角摆放，三条视觉约定：
 * - **贴边**：容器直接压到屏幕角上，只留 1~3dp，不做成浮在中间的胶囊；
 * - **靠角一侧留 32dp**：曲面屏的圆角会把贴边的文字切掉，那一侧必须让出空间；
 * - **只圆内侧一个角**：贴着屏幕的那两个角保持直角，视觉上才像"贴在角上"。
 *
 * 内容按「页 / 时间 / 进度 / 章节」四段拼，每段可单独关掉；四段全关时整条不绘制。
 * 时间自己走秒：Activity 的进度回调只在翻页时触发，靠它刷新会让时钟停住。
 */
@Composable
fun ReaderInfoBar(
    position: Int,
    showPage: Boolean,
    showTime: Boolean,
    showProgress: Boolean,
    showChapter: Boolean,
    page: Int,
    total: Int,
    percent: Int,
    chapterIndex: Int,
    chapterCount: Int,
    modifier: Modifier = Modifier,
) {
    if (position < 0 || position > 3) return

    val parts =
        buildList {
            if (showPage && total > 0) add("$page/$total")
            if (showTime) add(currentTimeText())
            if (showProgress && percent in 0..100) add("$percent%")
            if (showChapter && chapterCount > 0) add(uiString(UiR.string.base_ui_chapter_count, chapterIndex + 1, chapterCount))
        }
    if (parts.isEmpty()) return

    val atTop = position == 0 || position == 1
    val atStart = position == 0 || position == 2

    // 只圆"朝内容"的那个角，贴屏幕的那两个角保持直角：
    // 左上 → 圆右下；右上 → 圆左下；左下 → 圆右上；右下 → 圆左上
    val shape =
        RoundedCornerShape(
            topStart = if (!atTop && !atStart) 8.dp else 0.dp,
            topEnd = if (!atTop && atStart) 8.dp else 0.dp,
            bottomStart = if (atTop && !atStart) 8.dp else 0.dp,
            bottomEnd = if (atTop && atStart) 8.dp else 0.dp,
        )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = shape,
        // 底衬本身贴住屏幕角，不留外边距。
        // 只跟随系统栏的可见性：系统栏显示时让位，隐藏（沉浸）时 inset 归零，
        // 于是自动紧贴屏幕边。这里**不能再并上 displayCutout**——刘海 inset 在
        // 沉浸模式下依然存在，会让信息栏永远离屏幕顶边差一截。
        modifier =
            modifier.windowInsetsPadding(
                if (atTop) WindowInsets.statusBars else WindowInsets.navigationBars,
            ),
    ) {
        Row(
            // 32dp 是**内边距**，不是外边距：底衬贴边，文字才躲开曲面屏圆角
            modifier =
                Modifier.padding(
                    start = if (atStart) 32.dp else 6.dp,
                    end = if (atStart) 6.dp else 32.dp,
                    top = if (atTop) 3.dp else 1.dp,
                    bottom = if (atTop) 1.dp else 3.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            parts.forEach { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * 当前时间文本，每 20 秒自动刷新。
 *
 * 20 秒而不是 1 秒：分钟级精度只需要在跨分钟时更新，每秒重组没有意义；
 * 20 秒的误差最多让分钟跳变晚 20 秒，肉眼看不出来。
 */
@Composable
private fun currentTimeText(): String {
    val format = remember { SimpleDateFormat.getTimeInstance(SimpleDateFormat.SHORT, Locale.getDefault()) }
    var text by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            text = format.format(Date())
        }
    }
    return text
}
