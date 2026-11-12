package com.crow.module_book.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.crow.base.R as baseR
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult

/**
 * 轻小说详情页（Compose 版）。
 *
 * 版式与漫画详情页一致：顶栏与封面/元信息/操作按钮固定，简介与卷列表滚动，
 * 选集标签滚到顶部后吸顶。差异：没有评论入口、没有分组选择器，卷时间固定显示 "--"。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NovelInfoScreen(
    title: String,
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    coverState: BookCoverState,
    metaState: BookMetaState,
    actionState: BookActionState,
    descState: BookDescState,
    fontScale: Float,
    chapterTabLabels: List<String>,
    chapterTabSelected: Int,
    volumes: List<NovelChapterResult>,
    readChapter: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onCoverClick: () -> Unit,
    onCollect: () -> Unit,
    onDownload: () -> Unit,
    onComment: () -> Unit,
    onReadNow: () -> Unit,
    onChapterTabSelect: (Int) -> Unit,
    onVolumeClick: (NovelChapterResult) -> Unit,
) {
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        // ---- 固定区：封面/元信息/操作按钮 ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = dimensionResource(baseR.dimen.base_dp10),
                    end = dimensionResource(baseR.dimen.base_dp10),
                    top = dimensionResource(baseR.dimen.base_dp5),
                ),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
            verticalAlignment = Alignment.Top,
        ) {
            BookCoverCard(
                state = coverState,
                onClick = onCoverClick,
                fontScale = fontScale,
            )
            BookMetaBlock(state = metaState)
        }

        BookActionRow(
            state = actionState,
            onCollect = onCollect,
            onDownload = onDownload,
            onComment = onComment,
            onReadNow = onReadNow,
            fontScale = fontScale,
            modifier = Modifier.padding(
                horizontal = dimensionResource(baseR.dimen.base_dp10),
                vertical = dimensionResource(baseR.dimen.base_dp5),
            ),
        )

        // ---- 可滚区：简介 + 吸顶选集 + 卷列表 ----
        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    item {
                        BookDescBlock(
                            state = descState,
                            fontScale = fontScale,
                            modifier = Modifier.padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp10),
                                vertical = dimensionResource(baseR.dimen.base_dp5),
                            ),
                        )
                    }

                    if (chapterTabLabels.isNotEmpty()) {
                        stickyHeader {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
                            ) {
                                BookTabRow(
                                    labels = chapterTabLabels,
                                    selectedIndex = chapterTabSelected,
                                    onSelect = onChapterTabSelect,
                                )
                            }
                        }
                    }

                    itemsIndexed(volumes) { index, volume ->
                        ChapterItemCard(
                            state = ChapterItemState(
                                name = volume.name,
                                // 卷没有发布时间，旧实现同样固定显示 "--"
                                time = "--",
                                isRead = readChapter != null && volume.name == readChapter,
                                showBottomDivider = index == volumes.lastIndex,
                            ),
                            onClick = { onVolumeClick(volume) },
                        )
                    }
                }
            }

            if (isError) {
                BookInfoErrorTips(text = errorText)
            }
        }
    }
}
