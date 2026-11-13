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
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import kotlin.math.roundToInt

/**
 * 轻小说详情页（Compose 版）。
 *
 * 与漫画详情页同一套滚动/吸附策略：窄屏下按钮行与标签行合成一个吸顶块，到顶后整块钉住、
 * 不会被顶走；宽屏（>= 840dp）左栏封面/元信息/按钮/简介，右栏选集与卷列表。
 * 差异：没有评论入口、没有分组选择器，卷时间固定显示 "--"。
 *
 * @param listState 由调用方持有：从阅读器返回、视图重建时滚动位置不丢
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
    listState: LazyListState,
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
                    // 宽屏也是按钮紧跟封面、简介在后
                    NovelActionRow(actionState, onCollect, onDownload, onComment, onReadNow, fontScale)
                    BookDescBlock(
                        state = descState,
                        fontScale = fontScale,
                        modifier = Modifier.padding(vertical = dimensionResource(baseR.dimen.base_dp5)),
                    )
                }
                Column(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    NovelTabRow(chapterTabLabels, chapterTabSelected, onChapterTabSelect)
                    // 宽屏卷列表是独立的一栏，可以直接做整页左右滑动
                    TabSlideContent(
                        selectedIndex = chapterTabSelected,
                        modifier = Modifier.weight(1f),
                    ) {
                        NovelVolumeBox(
                            isRefreshing = isRefreshing,
                            isError = isError,
                            errorText = errorText,
                            volumes = volumes,
                            readChapter = readChapter,
                            listState = listState,
                            onRefresh = onRefresh,
                            onVolumeClick = onVolumeClick,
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
                        item { NovelCoverAndMeta(coverState, metaState, fontScale, onCoverClick) }
                        stickyHeader {
                            Surface(color = MaterialTheme.colorScheme.background) {
                                BookCollapsingHeader(
                                    state = collapseState,
                                    action = {
                                        NovelActionRow(
                                            actionState, onCollect, onDownload, onComment, onReadNow, fontScale,
                                        )
                                    },
                                    tabs = {
                                        NovelTabRow(chapterTabLabels, chapterTabSelected, onChapterTabSelect)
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
                        itemsIndexed(volumes) { index, volume ->
                            // 切分段标签时卷从侧向滑入：位移挂在条目上，不改布局、不丢滚动位置
                            val slideX = rememberTabSlideX(chapterTabSelected)
                            Box(modifier = Modifier.offset { IntOffset(slideX.value.roundToInt(), 0) }) {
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
private fun NovelActionRow(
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
private fun NovelVolumeBox(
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
