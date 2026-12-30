package com.crow.mangax.ui.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 左侧占用剩余宽度并允许横向滚动，避免窄屏压缩右侧站点文案。
 * 方向按钮复用现有图标组件，保持 48dp 命中区且不重复绘制。
 */
@Composable
public fun SortRow(
    sortLabel: String,
    updateTimeLabel: String,
    hotLabel: String,
    byHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    siteButton: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = 10.dp,
                    top = 2.5.dp,
                    end = 10.dp,
                ),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sortLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilterChip(
                selected = !byHot,
                onClick = { if (byHot) onToggleField(false) },
                label = {
                    Text(
                        text = updateTimeLabel,
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
            FilterChip(
                selected = byHot,
                onClick = { if (!byHot) onToggleField(true) },
                label = {
                    Text(
                        text = hotLabel,
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (siteButton != null) {
                siteButton()
            }
            SortDirectionButton(
                descending = !ascending,
                description =
                    stringResource(
                        if (ascending) {
                            com.crow.mangax.R.string.mangax_detail_display_sort_desc
                        } else {
                            com.crow.mangax.R.string.mangax_detail_display_sort_asc
                        },
                    ),
                onClick = { onToggleDirection(!ascending) },
            )
        }
    }
}
