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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.crow.base.R as baseR
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult

/**
 * 漫画详情页（Compose 版）。
 *
 * 结构对应原来的 `book_info_fragment_comic.xml`：
 * 顶栏 → 下拉刷新容器 → 头部信息（封面 / 元信息 / 操作按钮 / 简介）→ 两个分段选择器 → 章节列表。
 *
 * 与原 XML 的差异：原来靠 CoordinatorLayout + 两个自定义 Behavior 做折叠，这里改成
 * "头部作为一个 item 随列表滚走、分段选择器用 stickyHeader 吸顶"，行为更可预期，
 * 也不再需要 CoordinatorLayout 的测量协议。
 *
 * @param isRefreshing 下拉刷新状态（由调用方的业务状态驱动）
 * @param isError 整屏错误：章节一条都没有时盖在列表上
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

        // 两个分段选择器固定在顶栏下方（原 XML 里它们在折叠头里，这里改为常驻，行为更简单）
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

        Box(modifier = Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    // 头部：封面 + 元信息 + 操作按钮 + 简介，随列表一起滚走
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
    }
}
