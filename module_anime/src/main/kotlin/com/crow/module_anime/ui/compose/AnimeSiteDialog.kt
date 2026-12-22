package com.crow.module_anime.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_anime.R as animeR

/**
 * 番剧站点弹窗的状态。
 *
 * @param visible 弹窗是否显示
 * @param staticSites 内置站点（顺序与设置里的"站点①…⑥"一致）
 * @param currentSite 当前选中的站点（与 staticSites 里的值比较）
 * @param dynamicSites 接口返回的可用站点
 * @param loading 动态站点加载中
 * @param error 动态站点加载失败，显示重试
 */
data class AnimeSiteDialogUiState(
    val visible: Boolean = false,
    val staticSites: List<String> = emptyList(),
    val currentSite: String = "",
    val dynamicSites: List<String> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    /** 当前正在使用的 host（不含协议）：动态站点列表按它判断选中 */
    val currentHost: String = "",
)

/**
 * 站点选择弹窗（Compose 版）。
 *
 * 上半是内置站点（单选），下半是接口返回的可用站点；点任意一项立即生效并关闭弹窗，
 * 与原 XML 弹窗的行为一致。
 */
@Composable
fun AnimeSiteDialog(
    state: AnimeSiteDialogUiState,
    onPickStatic: (Int) -> Unit,
    onPickDynamic: (String) -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.visible) return
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text =
                            androidx.compose.ui.res
                                .stringResource(animeR.string.anime_site_setting),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = uiString(UiR.string.base_action_close))
                    }
                }
                Text(
                    text =
                        androidx.compose.ui.res
                            .stringResource(mangaR.string.mangax_site_tips),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    item {
                        Text(
                            text =
                                androidx.compose.ui.res
                                    .stringResource(mangaR.string.mangax_site_static),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    itemsIndexed(state.staticSites) { index, site ->
                        SiteRow(
                            label = staticSiteLabel(index),
                            // 内置列表里有的带 `=` 填充、有的不带，两边都去掉填充再比
                            selected = site.trimEnd('=') == state.currentSite.trimEnd('='),
                            onClick = { onPickStatic(index) },
                        )
                    }
                    item {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text =
                                androidx.compose.ui.res
                                    .stringResource(mangaR.string.mangax_site_dynamic),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    if (state.loading) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier =
                                        Modifier
                                            .padding(vertical = 12.dp)
                                            .size(24.dp),
                                )
                            }
                        }
                    }
                    if (state.error) {
                        item {
                            TextButton(onClick = onReload) {
                                Text(
                                    text =
                                        androidx.compose.ui.res
                                            .stringResource(baseR.string.base_retry),
                                )
                            }
                        }
                    }
                    items(state.dynamicSites) { url ->
                        SiteRow(
                            label = url,
                            // 动态站点给的是完整地址，按 host 与当前站点比较才能看出正在用哪一个
                            selected = url.removePrefix("https://").removePrefix("http://").trimEnd('/') == state.currentHost,
                            onClick = { onPickDynamic(url) },
                        )
                    }
                }
            }
        }
    }
}

/** 内置站点的显示名：首选站点 / 站点①…⑥ */
@Composable
private fun staticSiteLabel(index: Int): String =
    when (index) {
        0 ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_main)
        1 ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_one)
        2 ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_two)
        3 ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_three)
        4 ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_four)
        5 ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_five)
        else ->
            androidx.compose.ui.res
                .stringResource(animeR.string.anime_site_six)
    }

/** 一行站点：单选圈 + 名称 */
@Composable
private fun SiteRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
