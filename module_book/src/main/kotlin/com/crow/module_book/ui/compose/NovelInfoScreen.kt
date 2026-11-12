package com.crow.module_book.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import com.crow.base.R as baseR
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult

/**
 * 轻小说详情页（Compose 版）。
 *
 * 与漫画详情页同一套适配策略：
 * - 窄屏（< 840dp）：除顶栏外整页可滚，操作按钮先吸顶、继续下滑后选集标签吸顶；
 * - 宽屏（>= 840dp）：左栏封面/元信息/按钮/简介，右栏选集与卷列表，各自滚动。
 * 差异：小说没有评论入口、没有分组选择器，卷时间固定显示 "--"。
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
    val isWide = LocalConfiguration.current.screenWidthDp >= 840
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    NovelCoverAndMeta(coverState, metaState, fontScale, onCoverClick)
                    BookActionRow(
                        state = actionState,
                        onCollect = onCollect,
                        onDownload = onDownload,
                        onComment = onComment,
                        onReadNow = onReadNow,
                        fontScale = fontScale,
                        modifier = Modifier.padding(vertical = dimensionResource(baseR.dimen.base_dp5)),
                    )
                    BookDescBlock(
                        state = descState,
                        fontScale = fontScale,
                        modifier = Modifier.padding(vertical = dimensionResource(baseR.dimen.base_dp5)),
                    )
                }

                Column(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    NovelTabRow(chapterTabLabels, chapterTabSelected, onChapterTabSelect)
                    NovelVolumeList(
                        isRefreshing = isRefreshing,
                        isError = isError,
                        errorText = errorText,
                        volumes = volumes,
                        readChapter = readChapter,
                        listState = listState,
                        onRefresh = onRefresh,
                        onVolumeClick = onVolumeClick,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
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
                    item { NovelCoverAndMeta(coverState, metaState, fontScale, onCoverClick) }

                    // 下滑后：操作按钮吸附顶部
                    stickyHeader {
                        BookActionRow(
                            state = actionState,
                            onCollect = onCollect,
                            onDownload = onDownload,
                            onComment = onComment,
                            onReadNow = onReadNow,
                            fontScale = fontScale,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                                    vertical = dimensionResource(baseR.dimen.base_dp5),
                                ),
                        )
                    }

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

                    // 继续下滑：选集标签吸顶
                    if (chapterTabLabels.isNotEmpty()) {
                        stickyHeader {
                            NovelTabRow(chapterTabLabels, chapterTabSelected, onChapterTabSelect)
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

            if (isError) BookInfoErrorTips(text = errorText)
        }
    }
}

@Composable
private fun NovelCoverAndMeta(
    coverState: BookCoverState,
    metaState: BookMetaState,
    fontScale: Float,
    onCoverClick: () -> Unit,
) {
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
        BookCoverCard(state = coverState, onClick = onCoverClick, fontScale = fontScale)
        BookMetaBlock(state = metaState)
    }
}

@Composable
private fun NovelTabRow(
    chapterTabLabels: List<String>,
    chapterTabSelected: Int,
    onChapterTabSelect: (Int) -> Unit,
) {
    if (chapterTabLabels.isEmpty()) return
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovelVolumeList(
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    volumes: List<NovelChapterResult>,
    readChapter: String?,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onVolumeClick: (NovelChapterResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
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
                itemsIndexed(volumes) { index, volume ->
                    ChapterItemCard(
                        state = ChapterItemState(
                            name = volume.name,
                            time = "--",
                            isRead = readChapter != null && volume.name == readChapter,
                            showBottomDivider = index == volumes.lastIndex,
                        ),
                        onClick = { onVolumeClick(volume) },
                    )
                }
            }
        }
        if (isError) BookInfoErrorTips(text = errorText)
    }
}
