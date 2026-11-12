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
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult

/**
 * 漫画详情页（Compose 版）。
 *
 * 版式：
 * - 顶栏 + 封面/元信息/操作按钮：**固定在页面上**，不随滚动消失；
 * - 简介与章节列表在下方一起滚动；
 * - 选集标签在简介之后，滚到顶部时**吸顶**（stickyHeader），
 *   这样简介滚走后顶部就是选集标签，简介不再占用空间。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ComicInfoScreen(
    title: String,
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    coverState: BookCoverState,
    metaState: BookMetaState,
    actionState: BookActionState,
    descState: BookDescState,
    fontScale: Float,
    moreTabLabels: List<String>,
    moreTabSelected: Int,
    chapterTabLabels: List<String>,
    chapterTabSelected: Int,
    chapters: List<ComicChapterResult>,
    readChapter: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onCoverClick: () -> Unit,
    onCollect: () -> Unit,
    onDownload: () -> Unit,
    onComment: () -> Unit,
    onReadNow: () -> Unit,
    onMoreTabSelect: (Int) -> Unit,
    onChapterTabSelect: (Int) -> Unit,
    onChapterClick: (ComicChapterResult) -> Unit,
) {
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        // ---- 固定区：封面/元信息/操作按钮（不随滚动）----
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

        // ---- 可滚区：简介 + 吸顶选集 + 章节列表 ----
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
                    // 简介：随列表一起滚走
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

                    // 选集标签：滚到顶部后吸顶
                    stickyHeader {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
                        ) {
                            if (moreTabLabels.isNotEmpty()) {
                                BookTabRow(
                                    labels = moreTabLabels,
                                    selectedIndex = moreTabSelected,
                                    onSelect = onMoreTabSelect,
                                )
                            }
                            if (chapterTabLabels.isNotEmpty()) {
                                BookTabRow(
                                    labels = chapterTabLabels,
                                    selectedIndex = chapterTabSelected,
                                    onSelect = onChapterTabSelect,
                                )
                            }
                        }
                    }

                    itemsIndexed(chapters) { index, chapter ->
                        ChapterItemCard(
                            state = ChapterItemState(
                                name = chapter.name,
                                time = chapter.datetimeCreated.orEmpty(),
                                isRead = readChapter != null && chapter.name == readChapter,
                                showBottomDivider = index == chapters.lastIndex,
                            ),
                            onClick = { onChapterClick(chapter) },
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
