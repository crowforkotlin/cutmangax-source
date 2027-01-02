package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.textOn
import com.crow.module_main.R
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.releaseContentOrNull
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 软件更新页。
 *
 * 结构从上到下：
 * 1. 当前版本；
 * 2. 更新内容（可展开，样式与版本历史页一致：一个版本一张卡）；
 * 3. 靠右的「检查更新」文字按钮；
 * 4. 自动检查更新、应用内更新两个开关。
 *
 * 为什么把「检查更新」放在更新内容下面而不是顶部：进这一页最常看的是"我现在是什么版本、
 * 这版改了什么"，确认完才决定要不要去查新版本，动作跟在内容后面更顺手。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSettingsScreen(
    embedded: Boolean = false,
    onBack: () -> Unit = {},
    /** 当前安装的版本，形如 `1.0.1 (2)` */
    currentVersion: String = "",
    /** 版本历史：最新的在前，与版本历史页同一份数据 */
    releases: List<Release> = emptyList(),
    isLoadingReleases: Boolean = false,
    autoCheckUpdate: Boolean = true,
    onAutoCheckUpdateChange: (Boolean) -> Unit = {},
    inAppUpdate: Boolean = true,
    onInAppUpdateChange: (Boolean) -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    checkingUpdate: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!embedded) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = uiString(SettingsTab.UPDATE.titleRes),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription =
                                        androidx.compose.ui.res
                                            .stringResource(com.crow.base.R.string.base_action_back),
                                )
                            }
                        },
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                                navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                    )
                },
            ) { padding ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 24.dp),
                ) {
                    UpdateContent(
                        currentVersion = currentVersion,
                        releases = releases,
                        isLoadingReleases = isLoadingReleases,
                        autoCheckUpdate = autoCheckUpdate,
                        onAutoCheckUpdateChange = onAutoCheckUpdateChange,
                        inAppUpdate = inAppUpdate,
                        onInAppUpdateChange = onInAppUpdateChange,
                        onCheckUpdate = onCheckUpdate,
                        checkingUpdate = checkingUpdate,
                    )
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
            ) {
                UpdateContent(
                    currentVersion = currentVersion,
                    releases = releases,
                    isLoadingReleases = isLoadingReleases,
                    autoCheckUpdate = autoCheckUpdate,
                    onAutoCheckUpdateChange = onAutoCheckUpdateChange,
                    inAppUpdate = inAppUpdate,
                    onInAppUpdateChange = onInAppUpdateChange,
                    onCheckUpdate = onCheckUpdate,
                    checkingUpdate = checkingUpdate,
                )
            }
        }
    }
}

@Composable
private fun UpdateContent(
    currentVersion: String,
    releases: List<Release>,
    isLoadingReleases: Boolean,
    autoCheckUpdate: Boolean,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    inAppUpdate: Boolean,
    onInAppUpdateChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    checkingUpdate: Boolean,
) {
    // 更新内容默认收起：这一页的主线是"看版本 → 决定要不要查新版本"，
    // 一进来就铺满历史版本会把检查更新挤到屏幕外
    // 列表刷新为空时重置展开状态，避免下次有版本时沿用旧的展开状态
    var expanded by rememberSaveable(releases.isNotEmpty()) { mutableStateOf(false) }

    SettingRow(
        title =
            androidx.compose.ui.res
                .stringResource(com.crow.base.R.string.base_action_current_version),
        value = currentVersion,
        showArrow = false,
        onClick = null,
    )

    UpdateHistorySection(
        releases = releases,
        isLoading = isLoadingReleases,
        expanded = expanded,
        onToggle = { expanded = !expanded },
    )

    // 靠右的文字按钮：主色，不带背景，与页面里其它"动作"区分开
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
    ) {
        TextButton(onClick = onCheckUpdate, enabled = !checkingUpdate) {
            Text(
                text = uiString(if (checkingUpdate) R.string.main_check_updating else UiR.string.base_action_check_update),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surfaceContainerLowest),
            )
        }
    }

    SettingSwitchRow(
        title =
            androidx.compose.ui.res
                .stringResource(com.crow.base.R.string.base_action_auto_update),
        description = uiString(UiR.string.base_ui_auto_hint),
        checked = autoCheckUpdate,
        onCheckedChange = onAutoCheckUpdateChange,
    )

    SettingSwitchRow(
        title =
            androidx.compose.ui.res
                .stringResource(com.crow.base.R.string.base_action_in_app_update),
        description = uiString(UiR.string.base_ui_update_hint),
        checked = inAppUpdate,
        onCheckedChange = onInAppUpdateChange,
    )
}

/**
 * 更新内容：可展开的历史版本列表。
 *
 * 样式与版本历史页一致（一个版本一张卡、点箭头展开改动内容），
 * 差别只在于这里是"就地展开一列"，不占一整页。
 */
@Composable
private fun UpdateHistorySection(
    releases: List<Release>,
    isLoading: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val hasReleases = releases.isNotEmpty()
    SettingRow(
        title =
            androidx.compose.ui.res
                .stringResource(com.crow.base.R.string.base_action_changes),
        description =
            if (!hasReleases) {
                if (isLoading) uiString(UiR.string.base_ui_fetching) else uiString(UiR.string.base_ui_no_releases)
            } else {
                uiString(UiR.string.base_ui_release_count, releases.size)
            },
        // 总列表为空或加载中时没有可展开内容，隐藏无效的展开/收起值，只保留加载或空说明。
        value =
            if (!hasReleases) {
                null
            } else if (expanded) {
                uiString(UiR.string.base_ui_collapse)
            } else {
                uiString(UiR.string.base_ui_expand)
            },
        showArrow = false,
        onClick = if (hasReleases) onToggle else null,
    )
    // 有版本就允许打开总列表，即使全部版本都没有正文，也能查看版本号与时间。
    if (expanded && hasReleases) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
        ) {
            releases.forEach { release ->
                Spacer(Modifier.size(8.dp))
                ReleaseCardForSettings(release)
            }
        }
    }
}

/**
 * 与版本历史页同款的版本卡片。
 *
 * 复用同一套视觉（图标 + 版本号 + 时间 + 可展开的改动内容），
 * 但展开状态各自记住，避免与历史页互相影响。
 */
@Composable
private fun ReleaseCardForSettings(release: Release) {
    // 与版本历史页共用同一正文判定：无正文时不构造展开操作与正文。
    val content = releaseContentOrNull(release.content)
    // 正文由非空变空时重置展开状态，避免残留旧的展开状态。
    var expanded by rememberSaveable(release.versionCode, content != null) { mutableStateOf(false) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = release.versionName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            release.time?.let { time ->
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 无正文时隐藏展开按钮，保留版本与日期。
            if (content != null) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        text = if (expanded) uiString(UiR.string.base_ui_collapse) else uiString(UiR.string.base_ui_expand),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surfaceContainerLowest),
                    )
                }
            }
        }
        // 仅在有正文且展开时构造正文，避免无正文时留下底部空白。
        if (content != null && expanded) {
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
        }
    }
}
