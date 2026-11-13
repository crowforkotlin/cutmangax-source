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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.IntOffset
import com.crow.base.R as baseR
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.mangax.ui.compose.animation.rememberTabSlideX
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import kotlin.math.roundToInt

/**
 * 漫画详情页（Compose 版）。
 *
 * 滚动与吸附（窄屏）：除顶栏外整页可滚；按钮行与选集标签行合成一个吸顶块，
 * 到顶后整块钉住、不会再被顶走（按钮里的评论入口始终在）。宽屏（>= 840dp）走左右两栏。
 *
 * @param listState 由调用方持有：从阅读器返回、视图重建时滚动位置不丢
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
    listState: LazyListState,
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
                    ComicCoverAndMeta(coverState, metaState, fontScale, onCoverClick)
                    // 宽屏也是按钮紧跟封面、简介在后
                    ComicActionRow(actionState, onCollect, onDownload, onComment, onReadNow, fontScale)
                    BookDescBlock(
                        state = descState,
                        fontScale = fontScale,
                        modifier = Modifier.padding(vertical = dimensionResource(baseR.dimen.base_dp5)),
                    )
                }
                Column(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    ComicTabRows(moreTabLabels, moreTabSelected, chapterTabLabels, chapterTabSelected, onMoreTabSelect, onChapterTabSelect)
                    // 宽屏章节列表是独立的一栏，可以直接做整页左右滑动
                    TabSlideContent(
                        selectedIndex = moreTabSelected * 1000 + chapterTabSelected,
                        modifier = Modifier.weight(1f),
                    ) {
                        ComicChapterBox(
                            isRefreshing = isRefreshing,
                            isError = isError,
                            errorText = errorText,
                            chapters = chapters,
                            readChapter = readChapter,
                            listState = listState,
                            onRefresh = onRefresh,
                            onChapterClick = onChapterClick,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
            // 吸附块：按钮行常驻，标签行随滚动连续折叠 / 展开（见 BookCollapsingHeader）
            val collapseState = rememberBookCollapseState()
            Column(modifier = Modifier.fillMaxSize()) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(collapseScrollModifier(collapseState)),
                        contentPadding = PaddingValues(bottom = dimensionResource(baseR.dimen.base_dp10)),
                    ) {
                        item { ComicCoverAndMeta(coverState, metaState, fontScale, onCoverClick) }
                        stickyHeader {
                            Surface(color = MaterialTheme.colorScheme.background) {
                                BookCollapsingHeader(
                                    state = collapseState,
                                    action = {
                                        ComicActionRow(
                                            actionState, onCollect, onDownload, onComment, onReadNow, fontScale,
                                        )
                                    },
                                    tabs = {
                                        ComicTabRows(
                                            moreTabLabels, moreTabSelected, chapterTabLabels, chapterTabSelected,
                                            onMoreTabSelect, onChapterTabSelect,
                                        )
                                    },
                                )
                            }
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
                        itemsIndexed(chapters) { index, chapter ->
                            // 切分组 / 分段标签时章节从侧向滑入：章节与封面、简介同在一个 LazyColumn 里，
                            // 没有独立容器可以整页滑动，所以位移挂在条目上（不改布局、不丢滚动位置）
                            val slideX = rememberTabSlideX(moreTabSelected * 1000 + chapterTabSelected)
                            Box(modifier = Modifier.offset { IntOffset(slideX.value.roundToInt(), 0) }) {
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
    }
}

@Composable
private fun ComicCoverAndMeta(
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
private fun ComicActionRow(
    actionState: BookActionState,
    onCollect: () -> Unit,
    onDownload: () -> Unit,
    onComment: () -> Unit,
    onReadNow: () -> Unit,
    fontScale: Float,
) {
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

@Composable
private fun ComicTabRows(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicChapterBox(
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    chapters: List<ComicChapterResult>,
    readChapter: String?,
    listState: LazyListState,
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
