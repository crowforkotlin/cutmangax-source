package com.crow.module_main.ui.compose.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.module_main.R
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.releaseContentOrNull
import com.crow.module_main.ui.compose.settings.SettingsPageFrame
import com.crow.module_main.ui.compose.settings.SettingsRowMinHeight
import com.crow.module_main.ui.viewmodel.ReleaseHistoryState
import com.crow.base.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateHistoryScreen(
    state: ReleaseHistoryState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    embedded: Boolean,
) {
    SettingsPageFrame(stringResource(R.string.main_about_version_history), onBack, embedded) {
        val entries = remember(state.releases) { releaseEntries(state.releases) }
        PullToRefreshBox(
            isRefreshing = state.loading && entries.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            ReleaseList {
                if (entries.isEmpty()) {
                    item {
                        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            when {
                                state.loading -> CircularProgressIndicator()
                                state.failed -> HistoryRetry(onRefresh)
                                else -> Text(stringResource(UiR.string.base_ui_no_releases))
                            }
                        }
                    }
                } else {
                    // 刷新失败时不遮住旧内容，列表仍可展开和滚动。
                    if (state.failed) item(key = "retry") { HistoryRetry(onRefresh) }
                    releaseCards(entries)
                }
            }
        }
    }
}

@Composable
internal fun ReleaseList(
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

internal fun LazyListScope.releaseCards(entries: List<ReleaseEntry>) {
    items(entries, key = { it.key }, contentType = { "release" }) { ReleaseCard(it.release) }
}

@Composable
internal fun HistoryRetry(onRefresh: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.main_history_load_failed),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(onClick = onRefresh) { Text(stringResource(UiR.string.base_retry)) }
    }
}

@Composable
private fun ReleaseCard(release: Release) {
    val content = releaseContentOrNull(release.content)
    var expanded by rememberSaveable(release.versionCode, content != null) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
    ) {
        Column {
            val toggle =
                if (content == null) {
                    Modifier
                } else {
                    val action = stringResource(if (expanded) UiR.string.base_ui_collapse else UiR.string.base_ui_expand)
                    val state = stringResource(if (expanded) R.string.main_history_expanded else R.string.main_history_collapsed)
                    Modifier
                        .semantics { stateDescription = state }
                        .clickable(onClickLabel = action, role = Role.Button) { expanded = !expanded }
                }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(toggle)
                        .heightIn(min = SettingsRowMinHeight)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = release.versionName.ifBlank { release.title.ifBlank { release.versionCode.toString() } },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    release.time?.trim()?.takeIf { it.isNotEmpty() }?.let { time ->
                        Text(
                            text = stringResource(R.string.main_update_time, time),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (content != null) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.primary,
                    )
                }
            }
            if (content != null) {
                AnimatedVisibility(visible = expanded) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                    )
                }
            }
        }
    }
}
