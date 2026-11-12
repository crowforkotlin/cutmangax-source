package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.dp
import com.crow.base.R as baseR
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult

/**
 * 轻小说详情页（Compose 版）。
 *
 * 版式与漫画详情页一致：顶栏固定 → 详情区固定（封面/元信息/按钮/简介）→ 选集标签固定 → 只有卷列表滚动。
 * 详情区同样限高 45% 屏幕高度，超出时在详情区内部滚动，避免长简介挤占列表的滑动区域。
 * 差异：小说没有评论入口、没有分组选择器，卷时间固定显示 "--"。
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
    val maxHeaderHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp

    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        // ---- 固定详情区（超高时内部滚动）----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeaderHeight)
                .verticalScroll(rememberScrollState()),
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
                BookCoverCard(
                    state = coverState,
                    onClick = onCoverClick,
                    fontScale = fontScale,
                )
                BookMetaBlock(state = metaState)
            }

            // 收藏 / 下载 / 继续阅读（小说没有评论入口）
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

            BookDescBlock(
                state = descState,
                fontScale = fontScale,
                modifier = Modifier.padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                    vertical = dimensionResource(baseR.dimen.base_dp5),
                ),
            )
        }

        // ---- 固定选集标签 ----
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

        // ---- 只有卷列表滚动 ----
        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = dimensionResource(baseR.dimen.base_dp10)),
                ) {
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
