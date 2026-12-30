package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.crow.module_main.R
import com.crow.base.R as baseR
import com.crow.module_book.R as bookR
import com.crow.module_bookshelf.R as bookshelfR

/**
 * 本机历史批量管理面板。
 *
 * 使用项目主题色的可滚动 [LazyColumn] 对话框，只展示当前账号、当前分类的本机记录；
 * 选择阶段与二次确认阶段都在同一面板内完成，返回或取消只改变面板状态，不删除任何数据。
 */
@Composable
internal fun HistoryBatchDialog(
    state: LocalHistoryBatchState,
    onToggle: (LocalHistoryDeleteKey) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onConfirm: (LocalHistoryBatchState) -> Unit,
    onDismiss: () -> Unit,
) {
    // 二次确认是面板内部阶段：返回键先退回选择，再退出面板，任何阶段都不直接删除
    var confirming by remember(state.account, state.novel) { mutableStateOf(false) }
    Dialog(
        onDismissRequest = {
            if (confirming) confirming = false else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier =
                    Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 6.dp,
            ) {
                if (confirming) {
                    BatchConfirmContent(
                        state = state,
                        onBack = { confirming = false },
                        onConfirm = {
                            if (state.selectedCount > 0) onConfirm(state)
                        },
                    )
                } else {
                    BatchSelectionContent(
                        state = state,
                        onToggle = onToggle,
                        onToggleAll = onToggleAll,
                        onCancel = onDismiss,
                        onNext = {
                            if (state.selectedCount > 0) confirming = true
                        },
                    )
                }
            }
        }
    }
}

/** 选择阶段：说明仅本机、全选控制、可滚动条目与取消 / 删除所选入口。 */
@Composable
private fun BatchSelectionContent(
    state: LocalHistoryBatchState,
    onToggle: (LocalHistoryDeleteKey) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onNext: () -> Unit,
) {
    val selectedState = stringResource(R.string.main_history_batch_selected_state)
    val unselectedState = stringResource(R.string.main_history_batch_unselected_state)
    val allSelectedState = if (state.allSelected) selectedState else unselectedState
    val categoryName = stringResource(if (state.novel) bookshelfR.string.bookshelf_novel else bookR.string.book_comic)
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.main_history_batch_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.main_history_batch_scope, categoryName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        item {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = state.allSelected,
                            enabled = state.items.isNotEmpty(),
                            role = Role.Checkbox,
                            onValueChange = onToggleAll,
                        ).semantics(mergeDescendants = true) {
                            stateDescription = allSelectedState
                        }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = state.allSelected,
                    onCheckedChange = null,
                    enabled = state.items.isNotEmpty(),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text =
                            stringResource(
                                if (state.allSelected) {
                                    R.string.main_history_batch_unselect_all
                                } else {
                                    R.string.main_history_batch_select_all
                                },
                            ),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.main_history_batch_selected_count,
                                state.selectedCount,
                                state.items.size,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (state.items.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.main_history_batch_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                )
            }
        } else {
            items(items = state.items) { item ->
                val key = localHistoryDeleteKey(item, state.novel)
                BatchItemRow(
                    item = item,
                    selected = key in state.selectedKeys,
                    selectedState = selectedState,
                    unselectedState = unselectedState,
                    onToggle = { onToggle(key) },
                )
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(baseR.string.base_action_cancel),
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    onClick = onNext,
                    enabled = state.selectedCount > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.main_history_batch_delete_selected),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 单条候选：整行是一个可勾选的无障碍节点，名称最多两行、进度最多两行适应大字号。 */
@Composable
private fun BatchItemRow(
    item: LocalHistoryItem,
    selected: Boolean,
    selectedState: String,
    unselectedState: String,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val progress =
        historyProgress(
            chapterName = item.mChapterName,
            page = item.mPage,
            chapterOnly = stringResource(baseR.string.base_ui_chapter_only),
        ) { page ->
            context.getString(baseR.string.base_ui_page, page)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = selected,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                ).semantics(mergeDescendants = true) {
                    stateDescription = if (selected) selectedState else unselectedState
                }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = selected,
            onCheckedChange = null,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.mName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = progress,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 二次确认阶段：再次说明不可撤销与不影响云端，返回可继续调整选择，不直接删除。 */
@Composable
private fun BatchConfirmContent(
    state: LocalHistoryBatchState,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.main_history_batch_confirm_title, state.selectedCount),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.main_history_batch_confirm_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(baseR.string.base_action_cancel),
                    textAlign = TextAlign.Center,
                )
            }
            TextButton(
                onClick = onConfirm,
                enabled = state.selectedCount > 0,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.main_history_batch_confirm_action),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
