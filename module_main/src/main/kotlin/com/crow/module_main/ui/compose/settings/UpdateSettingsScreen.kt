package com.crow.module_main.ui.compose.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.SettingsIdentityCard
import com.crow.mangax.ui.compose.SettingsInfoGroup
import com.crow.module_main.R
import com.crow.module_main.ui.compose.update.HistoryRetry
import com.crow.module_main.ui.compose.update.ReleaseList
import com.crow.module_main.ui.compose.update.releaseCards
import com.crow.module_main.ui.compose.update.releaseEntries
import com.crow.module_main.ui.viewmodel.ReleaseHistoryState
import com.crow.module_main.ui.viewmodel.UpdateReport
import com.crow.base.R as UiR

@Composable
internal fun UpdateSettingsScreen(
    embedded: Boolean,
    onBack: () -> Unit,
    currentVersion: String,
    history: ReleaseHistoryState,
    onRefreshHistory: () -> Unit,
    autoCheckUpdate: Boolean,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    inAppUpdate: Boolean,
    onInAppUpdateChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    updateCheck: UpdateCheck,
    lastCheck: UpdateReport?,
) {
    val listState = rememberLazyListState()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val locate = LocalSettingsLocate.current
    // 搜索命中时，先让离屏的设置区重新进入组合，再由具体控件定位并高亮。
    LaunchedEffect(locate?.sequence) {
        if (locate != null && listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }
    val entries = remember(history.releases, expanded) { if (expanded) releaseEntries(history.releases) else emptyList() }
    SettingsPageFrame(stringResource(SettingsTab.UPDATE.titleRes), onBack, embedded) {
        ReleaseList(listState) {
            item(key = "settings") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CurrentVersionCard(currentVersion, updateCheck, lastCheck, onCheckUpdate)
                    SettingsInfoGroup(
                        first = {
                            SettingSwitchRow(
                                title = stringResource(UiR.string.base_action_auto_update),
                                description = stringResource(UiR.string.base_ui_auto_hint),
                                checked = autoCheckUpdate,
                                onCheckedChange = onAutoCheckUpdateChange,
                            )
                        },
                        second = {
                            SettingSwitchRow(
                                title = stringResource(UiR.string.base_action_in_app_update),
                                description = stringResource(UiR.string.base_ui_update_hint),
                                checked = inAppUpdate,
                                onCheckedChange = onInAppUpdateChange,
                            )
                        },
                    )
                    UpdateHistorySection(history, expanded, { expanded = !expanded }, onRefreshHistory)
                }
            }
            if (history.failed && history.releases.isNotEmpty()) {
                item(key = "retry") { HistoryRetry(onRefreshHistory) }
            }
            releaseCards(entries)
        }
    }
}

@Composable
private fun CurrentVersionCard(
    currentVersion: String,
    updateCheck: UpdateCheck,
    lastCheck: UpdateReport?,
    onCheckUpdate: () -> Unit,
) {
    val versionLabel = stringResource(UiR.string.base_action_current_version)
    val checkingUpdate = updateCheck == UpdateCheck.CHECKING
    Box(Modifier.fillMaxWidth().settingsLocateEffect(versionLabel).semantics { liveRegion = LiveRegionMode.Polite }) {
        SettingsIdentityCard(
            title = currentVersion.ifBlank { stringResource(UiR.string.base_app_name) },
            caption = updateSummary(updateCheck, lastCheck, versionLabel),
            image = {
                Icon(Icons.Filled.Update, contentDescription = null, modifier = Modifier.size(56.dp))
            },
            action = {
                Button(onClick = onCheckUpdate, enabled = !checkingUpdate) {
                    if (checkingUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = LocalContentColor.current,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(if (checkingUpdate) R.string.main_check_updating else UiR.string.base_action_check_update))
                }
            },
        )
    }
}

@Composable
private fun updateSummary(
    state: UpdateCheck,
    report: UpdateReport?,
    versionLabel: String,
): String {
    val version =
        report
            ?.check
            ?.info
            ?.latest
            ?.versionName
    val status =
        when (state) {
            UpdateCheck.IDLE, UpdateCheck.CHECKING -> return versionLabel
            UpdateCheck.CURRENT ->
                stringResource(
                    if (report?.check?.partial ==
                        true
                    ) {
                        R.string.main_update_partial
                    } else {
                        R.string.main_update_tips
                    },
                )
            UpdateCheck.FAILED -> stringResource(R.string.main_update_error)
            UpdateCheck.NO_CHANNEL -> stringResource(R.string.main_update_no_channel)
            UpdateCheck.AVAILABLE ->
                if (version.isNullOrBlank()) {
                    stringResource(R.string.main_update_available)
                } else {
                    stringResource(R.string.main_update_version_available, version)
                }
        }
    if (report == null) return status
    val time = DateUtils.formatDateTime(LocalContext.current, report.checkedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
    return stringResource(if (report.manual) R.string.main_update_manual_at else R.string.main_update_auto_at, time, status)
}

@Composable
private fun UpdateHistorySection(
    state: ReleaseHistoryState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRefresh: () -> Unit,
) {
    val hasReleases = state.releases.isNotEmpty()
    val description =
        when {
            hasReleases -> stringResource(UiR.string.base_ui_release_count, state.releases.size)
            state.loading -> stringResource(UiR.string.base_ui_fetching)
            state.failed -> stringResource(R.string.main_history_load_failed)
            else -> stringResource(UiR.string.base_ui_no_releases)
        }
    val value =
        when {
            hasReleases -> stringResource(if (expanded) UiR.string.base_ui_collapse else UiR.string.base_ui_expand)
            state.failed -> stringResource(UiR.string.base_retry)
            else -> null
        }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        SettingRow(
            title = stringResource(UiR.string.base_action_changes),
            icon = Icons.Filled.History,
            description = description,
            value = value,
            showArrow = false,
            onClick =
                when {
                    hasReleases -> onToggle
                    state.failed -> onRefresh
                    else -> null
                },
        )
    }
}
