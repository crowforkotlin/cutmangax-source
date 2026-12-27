@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.canvas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.crow.module_book.R
import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 章节评论底部弹层。
 *
 * 用 Compose 弹层承载列表与输入框，避免与外层 `HorizontalPager` / `ComicZoomableViewport` 产生横滑冲突。
 */
@Composable
fun ComicChapterCommentSheet(
    visible: Boolean,
    commentTotalCount: Int,
    chapterSubtitle: String,
    comments: LazyPagingItems<ComicCommentListResult>?,
    input: String,
    submitEnabled: Boolean,
    isRefreshing: Boolean,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeight = LocalConfiguration.current.screenHeightDp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = (screenHeight * 0.78f).dp)
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp15)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            if (commentTotalCount > 0) {
                                stringResource(R.string.book_comment_comic_title_count, commentTotalCount)
                            } else {
                                stringResource(R.string.book_comment_comic_title)
                            },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (chapterSubtitle.isNotBlank()) {
                        Text(
                            text = chapterSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(baseR.string.base_action_close))
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp5)),
            )

            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                if (comments == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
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
                                    Text(text = stringResource(mangaR.string.mangax_retry))
                                }
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(
                                    count = comments.itemCount,
                                    key =
                                        comments.itemKey { item ->
                                            item.mId.takeIf { it != 0 }?.let { "chapter-comment-$it" }
                                                ?: "chapter-comment-${item.hashCode()}"
                                        },
                                ) { index ->
                                    val item = comments[index]
                                    if (item != null) {
                                        ChapterCommentRow(item)
                                    } else {
                                        ChapterCommentPlaceholder(comments)
                                    }
                                }

                                val append = comments.loadState.append
                                if (append is LoadState.Loading || append is LoadState.Error) {
                                    item(key = "comment_append_footer") {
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
                                                        Text(text = stringResource(mangaR.string.mangax_retry))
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dimensionResource(baseR.dimen.base_dp10),
                            vertical = dimensionResource(baseR.dimen.base_dp5),
                        ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 200) onInputChange(it) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(text = stringResource(R.string.book_comment_input_hint)) },
                    shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp7_5)),
                    maxLines = 4,
                )
                Button(
                    onClick = onSubmit,
                    enabled = submitEnabled,
                    shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp7_5)),
                ) {
                    Text(
                        text = stringResource(R.string.book_comment_submit),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterCommentRow(item: ComicCommentListResult) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                    vertical = dimensionResource(baseR.dimen.base_dp10),
                ),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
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
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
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

/** 评论占位行固定高度，避免一帧内组合全部空槽连续触发 Prepend。 */
@Composable
private fun ChapterCommentPlaceholder(comments: LazyPagingItems<*>) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(72.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (comments.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { comments.retry() }) {
                Text(text = stringResource(mangaR.string.mangax_retry))
            }
        } else {
            CircularProgressIndicator(modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)))
        }
    }
}
