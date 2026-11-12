package com.crow.module_book.ui.compose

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
 * 版式对齐原 XML 布局：
 * 顶栏 → 封面（左）与元信息（右）并排 → 操作按钮行 → 主题标签与简介 → 分组/分段选择器 → 章节列表。
 * 整页随列表滚动（原实现用 CoordinatorLayout 折叠头部，这里改成头部随内容滚走，顺序与视觉层级保持一致）。
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        Box(modifier = Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    // 封面 + 元信息：左右并排（原来就是这样，封面占左侧固定宽度）
                    item {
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
                    }

                    // 收藏 / 下载 / 评论 / 继续阅读
                    item {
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
                    }

                    // 主题标签 + 简介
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

                    // 分组选择器 + 章节分段选择器（在原布局里位于简介下方、章节列表上方）
                    if (moreTabLabels.isNotEmpty() || chapterTabLabels.isNotEmpty()) {
                        item {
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
                    }

                    // 章节列表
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

            // 整屏错误：章节一条都没有时才盖上来，点一下重试
            if (isError) {
                BookInfoErrorTips(text = errorText)
            }
        }
    }
}
