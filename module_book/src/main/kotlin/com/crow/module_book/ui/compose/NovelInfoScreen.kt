package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.crow.base.R as baseR
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult

/**
 * 轻小说详情页（Compose 版）。
 *
 * 结构与漫画详情页一致，差异：
 * - 没有评论入口（服务端已关闭该功能，操作按钮里不显示）；
 * - 没有分组选择器（小说只有卷），只有章节分段选择器；
 * - 章节列表就是卷列表，时间固定显示 "--"。
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        // 章节分段选择器固定在顶栏下方（小说没有分组选择器）
        if (chapterTabLabels.isNotEmpty()) {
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

        Box(modifier = Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                                    vertical = dimensionResource(baseR.dimen.base_dp5),
                                ),
                            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                        ) {
                            BookCoverCard(
                                state = coverState,
                                onClick = onCoverClick,
                                fontScale = fontScale,
                            )
                            BookMetaBlock(state = metaState)
                            BookActionRow(
                                state = actionState,
                                onCollect = onCollect,
                                onDownload = onDownload,
                                onComment = onComment,
                                onReadNow = onReadNow,
                                fontScale = fontScale,
                            )
                            BookDescBlock(state = descState, fontScale = fontScale)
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
