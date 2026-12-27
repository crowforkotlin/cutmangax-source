package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.crow.module_book.model.resp.comic_comment_total.ComicTotalCommentResult
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 评论弹层（Compose 版）。
 *
 * 结构对应原来的 `book_fragment_info_comment.xml`：
 * 顶栏（标题 + 关闭）→ 评论输入框 + 发送 → 下拉刷新容器 → 评论列表。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentSheet(
    title: String,
    subtitle: String?,
    isRefreshing: Boolean,
    comments: LazyPagingItems<ComicTotalCommentResult>,
    input: String,
    submitEnabled: Boolean,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // 顶栏
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = dimensionResource(baseR.dimen.base_dp10),
                        vertical = dimensionResource(baseR.dimen.base_dp5),
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(onClick = onClose) {
                Text(
                    text =
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_close),
                )
            }
        }

        // 输入框 + 发送
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text(text = uiString(UiR.string.base_ui_comment)) },
                maxLines = 3,
            )
            TextButton(onClick = onSubmit, enabled = submitEnabled) {
                Text(
                    text =
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_send),
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 列表
        val refreshState = comments.loadState.refresh
        val refreshing = isRefreshing || refreshState is LoadState.Loading
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (refreshState is LoadState.Error && comments.itemCount == 0) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { comments.retry() }) {
                        Text(text = uiString(UiR.string.base_ui_retry))
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        count = comments.itemCount,
                        key =
                            comments.itemKey { item ->
                                item.mId.takeIf { it != 0 }?.let { "comment-$it" } ?: "comment-${item.hashCode()}"
                            },
                    ) { index ->
                        val item = comments[index]
                        if (item != null) {
                            CommentRow(item)
                        } else {
                            CommentPlaceholder(comments)
                        }
                    }
                    // 分页页脚：加载中 / 失败重试
                    val append = comments.loadState.append
                    if (append is LoadState.Loading || append is LoadState.Error) {
                        item {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (append) {
                                    is LoadState.Loading ->
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                                        )
                                    is LoadState.Error ->
                                        TextButton(onClick = { comments.retry() }) {
                                            Text(text = uiString(UiR.string.base_ui_retry))
                                        }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一条评论：头像 + 昵称/时间 + 正文 */
@Composable
private fun CommentRow(item: ComicTotalCommentResult) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                    vertical = dimensionResource(baseR.dimen.base_dp5),
                ),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
    ) {
        AsyncImage(
            model = item.mUserAvatar,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.mUserName.orEmpty().ifBlank { uiString(UiR.string.base_ui_anonymous) },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = item.mCreateAt,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = item.mComment,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** 评论占位行固定高度，避免网格 / 列表一帧内组合全部空槽连续触发 Prepend。 */
@Composable
private fun CommentPlaceholder(comments: LazyPagingItems<*>) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(72.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (comments.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { comments.retry() }) {
                Text(text = uiString(UiR.string.base_ui_retry))
            }
        } else {
            CircularProgressIndicator(modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)))
        }
    }
}
