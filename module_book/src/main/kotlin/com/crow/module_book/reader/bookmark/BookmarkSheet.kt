@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.bookmark

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import com.crow.module_book.reader.novel.formatNovelBookmarkTime
import com.crow.base.R as baseR

/**
 * 共享书签抽屉：复用目录抽屉的主题、透明遮罩与六成屏高约束，
 * 只由调用方提供条目字段与删除描述，列表外观、时间格式与删除确认保持一致。
 */
@Composable
internal fun <T> BookmarkSheet(
    visible: Boolean,
    items: List<T>,
    loading: Boolean,
    loadFailed: Boolean,
    saving: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onAddCurrent: () -> Unit,
    onPick: (T) -> Unit,
    onDelete: (T) -> Unit,
    itemKey: (T) -> String,
    itemMeta: @Composable (T) -> String,
    itemExcerpt: (T) -> String,
    itemCreatedAt: (T) -> Long,
    itemDeleteLabel: @Composable (T) -> String,
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 与目录一致固定最多占六成屏高，窄屏与大字号时列表内部滚动而不是顶起面板
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val listState = rememberLazyListState()
    var pendingDelete by remember { mutableStateOf<T?>(null) }
    val transparent = Color.Transparent

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(dimensionResource(baseR.dimen.base_dp32)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(dimensionResource(baseR.dimen.base_dp32))
                            .height(dimensionResource(baseR.dimen.base_dp4))
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(dimensionResource(baseR.dimen.base_dp2_5)),
                            ),
                )
            }
        },
        scrimColor = transparent,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = dimensionResource(baseR.dimen.base_dp15),
                            end = dimensionResource(baseR.dimen.base_dp10),
                            bottom = dimensionResource(baseR.dimen.base_dp5),
                        ),
            ) {
                Text(
                    text = stringResource(R.string.book_bookmarks_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics { heading() },
                )
                BookmarkSheetActionButton(
                    text = stringResource(R.string.book_bookmarks_add),
                    enabled = !loading && !saving && !loadFailed,
                    onClick = onAddCurrent,
                )
            }
            LazyColumn(
                state = listState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = (screenHeight * 0.6f).dp),
            ) {
                when {
                    loading -> {
                        item(key = "loading") {
                            BookmarkSheetMessage(text = stringResource(R.string.book_bookmarks_loading))
                        }
                    }
                    loadFailed -> {
                        item(key = "load_failed") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BookmarkSheetMessage(text = stringResource(R.string.book_bookmarks_load_failed))
                                BookmarkSheetActionButton(
                                    text = stringResource(R.string.book_bookmarks_retry),
                                    enabled = !saving,
                                    onClick = onRetry,
                                )
                            }
                        }
                    }
                    items.isEmpty() -> {
                        item(key = "empty") {
                            BookmarkSheetMessage(text = stringResource(R.string.book_bookmarks_empty))
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = items,
                            key = { _, item -> itemKey(item) },
                        ) { _, item ->
                            BookmarkSheetRow(
                                meta = itemMeta(item),
                                excerpt = itemExcerpt(item),
                                createdAt = itemCreatedAt(item),
                                deleteLabel = itemDeleteLabel(item),
                                enabled = !saving,
                                onClick = { onPick(item) },
                                onDelete = { pendingDelete = item },
                            )
                        }
                    }
                }
            }
            Box(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
        }
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.book_bookmarks_delete_title)) },
            text = { Text(stringResource(R.string.book_bookmarks_delete_message)) },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        pendingDelete = null
                        onDelete(deleteTarget)
                    },
                ) {
                    Text(stringResource(R.string.book_bookmarks_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.book_bookmarks_cancel))
                }
            },
        )
    }
}

@Composable
private fun BookmarkSheetActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                horizontal = dimensionResource(baseR.dimen.base_dp15),
                vertical = dimensionResource(baseR.dimen.base_dp5),
            ),
    ) {
        Text(
            text = text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BookmarkSheetMessage(text: String) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp)
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp15)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BookmarkSheetRow(
    meta: String,
    excerpt: String,
    createdAt: Long,
    deleteLabel: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val time = remember(createdAt) { formatNovelBookmarkTime(createdAt) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(
                    start = dimensionResource(baseR.dimen.base_dp15),
                    end = dimensionResource(baseR.dimen.base_dp5),
                    top = dimensionResource(baseR.dimen.base_dp10),
                    bottom = dimensionResource(baseR.dimen.base_dp10),
                ),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (excerpt.isNotBlank()) {
                Text(
                    text = excerpt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
                )
            }
            if (time.isNotBlank()) {
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
                )
            }
        }
        IconButton(
            onClick = onDelete,
            enabled = enabled,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = deleteLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
