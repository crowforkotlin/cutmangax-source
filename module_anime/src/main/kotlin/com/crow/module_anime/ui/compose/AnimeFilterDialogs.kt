package com.crow.module_anime.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.crow.module_anime.R
import com.crow.module_anime.model.entity.AnimeCategory
import java.util.Calendar
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 年份选择弹窗。
 *
 * 选项是"全部 + 今年起往前 20 年"，与旧实现一样共 22 个；数量由代码决定而不是接口，
 * 所以用 [FlowRow] 换行、外层可滚动，不用固定列数的网格。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YearDialog(
    selected: Int,
    onPick: (Int, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = stringResource(mangaR.string.mangax_all)
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val items =
        remember(all, currentYear) {
            List(22) { index ->
                when (index) {
                    0 -> all
                    1 -> currentYear.toString()
                    else -> (currentYear - (index - 1)).toString()
                }
            }
        }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp10))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.anime_year),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = stringResource(baseR.string.base_action_close))
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp10)),
                    thickness = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                FlowRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(dimensionResource(baseR.dimen.base_dp5)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    items.forEachIndexed { index, label ->
                        FilterChip(
                            selected = index == selected,
                            onClick = { onPick(index, label) },
                            label = { Text(text = label, fontWeight = FontWeight.Bold) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 类别选择弹窗。
 *
 * 选项来自筛选项接口（实测 20 项），第一项固定为「全部」；选中后按 path_word 传给列表接口的 theme 参数。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryDialog(
    categories: List<AnimeCategory>,
    selected: Int,
    onPick: (Int, AnimeCategory?) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = stringResource(mangaR.string.mangax_all)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp10))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.anime_category),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = stringResource(baseR.string.base_action_close))
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp10)),
                    thickness = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                FlowRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(dimensionResource(baseR.dimen.base_dp5)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    FilterChip(
                        selected = selected == 0,
                        onClick = { onPick(0, null) },
                        label = { Text(text = all, fontWeight = FontWeight.Bold) },
                    )
                    categories.forEachIndexed { index, category ->
                        FilterChip(
                            selected = selected == index + 1,
                            onClick = { onPick(index + 1, category) },
                            label = { Text(text = category.name, fontWeight = FontWeight.Bold) },
                        )
                    }
                }
            }
        }
    }
}
