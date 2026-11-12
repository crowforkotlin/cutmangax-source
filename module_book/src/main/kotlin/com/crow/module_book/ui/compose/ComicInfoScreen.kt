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
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult

/**
 * 漫画详情页（Compose 版）。
 *
 * 版式：顶栏固定 → 详情区固定（封面/元信息/按钮/简介）→ 选集标签固定 → 只有章节列表滚动。
 *
 * 详情区自身可以很高（简介长），所以给它加了"最大高度 + 内部可滚动"：
 * 不超过屏幕高度的 45% 时正常铺开，超过就在详情区内部滚动，
 * 保证章节列表始终留出可滑动区域，不会被长简介挤没。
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
    // 详情区最多占屏幕高度的 45%：再长就在详情区内部滚，别把章节列表挤没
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
            // 封面 + 元信息：左右并排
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

            // 收藏 / 下载 / 评论 / 继续阅读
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

            // 主题标签 + 简介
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
        if (moreTabLabels.isNotEmpty() || chapterTabLabels.isNotEmpty()) {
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

        // ---- 只有章节列表滚动 ----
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
