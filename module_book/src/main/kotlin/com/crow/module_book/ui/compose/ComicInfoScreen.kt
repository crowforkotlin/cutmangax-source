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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import com.crow.base.R as baseR
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult

/**
 * 漫画详情页（Compose 版）。
 *
 * 布局按窗口宽度分两种（参考 animeko 的宽屏适配思路：宽屏走左右两栏，窄屏单栏）：
 *
 * - 窄屏（< 840dp）：除顶栏外整页可滚。下滑时**操作按钮吸附顶部**，继续下滑**选集标签吸顶**
 *   （Compose 的 stickyHeader 会让后一个替换前一个，正好是这个效果）。
 * - 宽屏（>= 840dp）：左栏放封面/元信息/按钮/简介（独立滚动），右栏放选集与章节列表，
 *   两栏各自滚动，避免在平板/折叠屏上把内容拉成一条超长的单列。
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
    val isWide = LocalConfiguration.current.screenWidthDp >= 840
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        if (isWide) {
            // ---- 宽屏：左右两栏 ----
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    CoverAndMeta(coverState, metaState, fontScale, onCoverClick)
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
                    TabRows(
                        moreTabLabels, moreTabSelected, chapterTabLabels, chapterTabSelected,
                        onMoreTabSelect, onChapterTabSelect,
                    )
                    ChapterListBox(
                        isRefreshing = isRefreshing,
                        isError = isError,
                        errorText = errorText,
                        chapters = chapters,
                        readChapter = readChapter,
                        listState = listState,
                        onRefresh = onRefresh,
                        onChapterClick = onChapterClick,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            // ---- 窄屏：单栏，按钮与选集依次吸顶 ----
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
                        CoverAndMeta(coverState, metaState, fontScale, onCoverClick)
                    }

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

                    // 继续下滑：选集标签吸顶（替换掉按钮）
                    stickyHeader {
                        TabRows(
                            moreTabLabels, moreTabSelected, chapterTabLabels, chapterTabSelected,
                            onMoreTabSelect, onChapterTabSelect,
                        )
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

            if (isError) BookInfoErrorTips(text = errorText)
        }
    }
}

/** 封面 + 元信息：左右并排 */
@Composable
private fun CoverAndMeta(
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

/** 分组 + 章节分段选择器 */
@Composable
private fun TabRows(
    moreTabLabels: List<String>,
    moreTabSelected: Int,
    chapterTabLabels: List<String>,
    chapterTabSelected: Int,
    onMoreTabSelect: (Int) -> Unit,
    onChapterTabSelect: (Int) -> Unit,
) {
    if (moreTabLabels.isEmpty() && chapterTabLabels.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        if (moreTabLabels.isNotEmpty()) {
            BookTabRow(labels = moreTabLabels, selectedIndex = moreTabSelected, onSelect = onMoreTabSelect)
        }
        if (chapterTabLabels.isNotEmpty()) {
            BookTabRow(labels = chapterTabLabels, selectedIndex = chapterTabSelected, onSelect = onChapterTabSelect)
        }
    }
}

/** 章节列表（含下拉刷新与整屏错误） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterListBox(
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    chapters: List<ComicChapterResult>,
    readChapter: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onRefresh: () -> Unit,
    onChapterClick: (ComicChapterResult) -> Unit,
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
        if (isError) BookInfoErrorTips(text = errorText)
    }
}
