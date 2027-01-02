package com.crow.mangax.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 个人资料和应用信息共用内容边界，超宽右栏中限制文字行长。 */
@Composable
fun SettingsInfoColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}

/** 以嵌入栏可用宽度决定排版，文字放大时给名称和说明保留整行空间。 */
@Composable
fun SettingsIdentityCard(
    title: String,
    caption: String,
    image: @Composable () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    val accent = colors.onPrimaryContainer.copy(alpha = 0.06f)
                    val edge = Offset(size.width, 0f)
                    drawCircle(accent, 76.dp.toPx(), center = edge)
                    drawCircle(accent, 94.dp.toPx(), center = edge, style = Stroke(1.dp.toPx()))
                    drawCircle(accent, 56.dp.toPx(), center = Offset(0f, size.height))
                }.padding(24.dp),
        ) {
            val inline = maxWidth >= 400.dp && LocalDensity.current.fontScale <= 1.3f
            val labels: @Composable () -> Unit = {
                val align = if (inline) TextAlign.Start else TextAlign.Center
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = align,
                )
                Text(
                    text = caption,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = align,
                )
                if (action != null) Box(Modifier.padding(top = 16.dp)) { action() }
            }
            if (inline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    image()
                    Column(Modifier.weight(1f)) { labels() }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    image()
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) { labels() }
                }
            }
        }
    }
}

/** 分组标题靠留白区分，仅在连续的复杂条目之间和独立的重置操作前分隔。 */
@Composable
fun SettingDivider(horizontalPadding: Dp = 24.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = horizontalPadding),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
fun SettingsInfoGroup(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column {
            first()
            SettingDivider()
            second()
        }
    }
}
