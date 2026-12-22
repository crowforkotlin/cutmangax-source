package com.crow.module_discover.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.crow.module_discover.R
import com.crow.base.R as baseR

/**
 * 排序行：`排序 | 更新时间 | 热度 | 升序/降序`。
 *
 * 浏览页与分类结果页共用同一套控件，避免两处样式漂移。
 */
@Composable
fun SortRow(
    byHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = dimensionResource(baseR.dimen.base_dp10),
                    top = dimensionResource(baseR.dimen.base_dp2_5),
                    end = dimensionResource(baseR.dimen.base_dp10),
                ),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.discover_sort),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilterChip(
            selected = !byHot,
            onClick = { if (byHot) onToggleField(false) },
            label = { Text(stringResource(R.string.discover_update_time), fontWeight = FontWeight.Bold) },
        )
        FilterChip(
            selected = byHot,
            onClick = { if (!byHot) onToggleField(true) },
            label = { Text(stringResource(R.string.discover_hot), fontWeight = FontWeight.Bold) },
        )
        TextButton(onClick = { onToggleDirection(!ascending) }) {
            Text(
                text =
                    stringResource(
                        if (ascending) R.string.discover_order_asc else R.string.discover_order_desc,
                    ),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
