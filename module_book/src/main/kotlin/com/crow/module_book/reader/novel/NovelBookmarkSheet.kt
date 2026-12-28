@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.crow.base.R as baseR

/**
 * 小说书签抽屉：复用目录抽屉的主题、透明遮罩与六成屏高约束，独立维护书签列表与删除确认。
 * 列表按最新在前展示卷/章节名、短摘要与添加时间；读取失败可重试，写操作期间禁用交互。
 */
@Composable
internal fun NovelBookmarkSheet(
    visible: Boolean,
    bookmarks: List<NovelBookmark>,
    loading: Boolean,
    loadFailed: Boolean,
    saving: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onAddCurrent: () -> Unit,
    onPick: (NovelBookmark) -> Unit,
    onDelete: (NovelBookmark) -> Unit,
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 与目录一致固定最多占六成屏高，窄屏与大字号时列表内部滚动而不是顶起面板
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val listState = rememberLazyListState()
    var pendingDelete by remember { mutableStateOf<NovelBookmark?>(null) }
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
                    bookmarks.isEmpty() -> {
                        item(key = "empty") {
                            BookmarkSheetMessage(text = stringResource(R.string.book_bookmarks_empty))
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = bookmarks,
                            key = { _, bookmark -> bookmark.positionKey },
                        ) { _, bookmark ->
                            NovelBookmarkRow(
                                bookmark = bookmark,
                                enabled = !saving,
                                onClick = { onPick(bookmark) },
                                onDelete = { pendingDelete = bookmark },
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
private fun NovelBookmarkRow(
    bookmark: NovelBookmark,
    enabled: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val meta = stringResource(R.string.book_bookmarks_volume_chapter, bookmark.volumeName, bookmark.chapterName)
    val time = remember(bookmark.createdAt) { formatNovelBookmarkTime(bookmark.createdAt) }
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
            if (bookmark.excerpt.isNotBlank()) {
                Text(
                    text = bookmark.excerpt,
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
                contentDescription = stringResource(R.string.book_bookmarks_delete_item, bookmark.chapterName),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 简洁书签轮廓，避免为底部入口引入扩展图标依赖。 */
@Composable
internal fun NovelBookmarkGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val width = size.width
        val height = size.height
        val path =
            Path().apply {
                moveTo(width * 0.24f, height * 0.12f)
                lineTo(width * 0.76f, height * 0.12f)
                lineTo(width * 0.76f, height * 0.88f)
                lineTo(width * 0.5f, height * 0.68f)
                lineTo(width * 0.24f, height * 0.88f)
                close()
            }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = width * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
