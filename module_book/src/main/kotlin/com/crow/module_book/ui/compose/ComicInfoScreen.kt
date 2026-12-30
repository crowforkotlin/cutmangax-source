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
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import com.crow.mangax.ui.compose.SortDirectionButton
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.mangax.ui.compose.animation.rememberTabTransition
import com.crow.module_book.R
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.crow.base.R as baseR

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
    cachedChapterIds: Set<String> = emptySet(),
    listState: LazyListState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onCoverClick: () -> Unit,
    onCollect: () -> Unit,
    onDownload: () -> Unit,
    onComment: () -> Unit,
    onReadNow: () -> Unit,
    /** 点简介里的 tag：跳分类结果页 */
    onThemeClick: (String) -> Unit = {},
    onMoreTabSelect: (Int) -> Unit,
    onChapterTabSelect: (Int) -> Unit,
    onChapterClick: (ComicChapterResult) -> Unit,
    chapterDescending: Boolean = false,
    onChapterSortToggle: () -> Unit = {},
) {
    val isWide = LocalConfiguration.current.screenWidthDp >= 840
    val scope = rememberCoroutineScope()
    val onSortToggle: () -> Unit = {
        onChapterSortToggle()
        if (isWide && chapters.isNotEmpty()) {
            // 宽屏右栏没有封面头，排序后回到当前分段开头，避免停留在旧下标的内容中间
            scope.launch { listState.scrollToItem(0) }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier =
                        Modifier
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
                        onThemeClick = onThemeClick,
                        fontScale = fontScale,
                        modifier = Modifier.padding(vertical = dimensionResource(baseR.dimen.base_dp5)),
                    )
                }
                Column(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    ComicTabRows(
                        moreTabLabels = moreTabLabels,
                        moreTabSelected = moreTabSelected,
                        chapterTabLabels = chapterTabLabels,
                        chapterTabSelected = chapterTabSelected,
                        chapterDescending = chapterDescending,
                        onMoreTabSelect = onMoreTabSelect,
                        onChapterTabSelect = onChapterTabSelect,
                        onChapterSortToggle = onSortToggle,
                    )
                    // 宽屏章节列表是独立的一栏，可以直接做整页左右滑动
                    TabSlideContent(
                        selectedIndex = moreTabSelected * 1000 + chapterTabSelected,
                        modifier = Modifier.weight(1f),
                    ) {
                        ComicChapterBox(
                            isRefreshing = isRefreshing,
                            isError = isError,
                            errorText = errorText,
                            onRetry = onRetry,
                            chapters = chapters,
                            readChapter = readChapter,
                            cachedChapterIds = cachedChapterIds,
                            listState = listState,
                            onRefresh = onRefresh,
                            onChapterClick = onChapterClick,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
            // 两层吸附：按钮先钉住，标签到按钮下方后钉住（见 BookPinnedStack）。
            // 列表里放两个与真实高度一致的占位，真内容画在叠层上，位置完全由滚动偏移决定
            val pinnedState = rememberBookPinnedStackState()
            // 一次切换的位移与淡入由外层持有、所有章节条目共用：整块一起动，观感接近容器动画，
            // 而列表始终在组合里，滚动位置不丢
            val tabTransition = rememberTabTransition(moreTabSelected * 1000 + chapterTabSelected)
            Column(modifier = Modifier.fillMaxSize()) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = dimensionResource(baseR.dimen.base_dp10)),
                        ) {
                            item { ComicCoverAndMeta(coverState, metaState, fontScale, onCoverClick) }
                            item { BookButtonsSlot(pinnedState) }
                            item {
                                BookDescBlock(
                                    state = descState,
                                    onThemeClick = onThemeClick,
                                    fontScale = fontScale,
                                    modifier =
                                        Modifier.padding(
                                            horizontal = dimensionResource(baseR.dimen.base_dp10),
                                            vertical = dimensionResource(baseR.dimen.base_dp5),
                                        ),
                                )
                            }
                            item { BookTabsSlot(pinnedState) }
                            itemsIndexed(chapters) { index, chapter ->
                                // 切分组 / 分段标签时章节从侧向滑入：章节与封面、简介同在一个 LazyColumn 里，
                                // 没有独立容器可以整页滑动，所以位移挂在条目上（不改布局、不丢滚动位置）
                                Box(
                                    modifier =
                                        Modifier
                                            .offset { IntOffset(tabTransition.offsetX.roundToInt(), 0) }
                                            .alpha(tabTransition.opacity),
                                ) {
                                    ChapterItemCard(
                                        state =
                                            ChapterItemState(
                                                name = chapter.name,
                                                time = chapter.datetimeCreated.orEmpty(),
                                                isRead = readChapter != null && chapter.name == readChapter,
                                                isCached = chapter.uuid != null && chapter.uuid in cachedChapterIds,
                                                showBottomDivider = index == chapters.lastIndex,
                                            ),
                                        onClick = { onChapterClick(chapter) },
                                    )
                                }
                            }
                        }

                        // 两层吸附：画在列表之上，位置直接由两个占位的滚动偏移决定
                        BookPinnedStack(
                            listState = listState,
                            state = pinnedState,
                            buttonsSlotIndex = 1,
                            tabsSlotIndex = 3,
                            buttons = {
                                ComicActionRow(
                                    actionState,
                                    onCollect,
                                    onDownload,
                                    onComment,
                                    onReadNow,
                                    fontScale,
                                )
                            },
                            tabs = {
                                ComicTabRows(
                                    moreTabLabels = moreTabLabels,
                                    moreTabSelected = moreTabSelected,
                                    chapterTabLabels = chapterTabLabels,
                                    chapterTabSelected = chapterTabSelected,
                                    chapterDescending = chapterDescending,
                                    onMoreTabSelect = onMoreTabSelect,
                                    onChapterTabSelect = onChapterTabSelect,
                                    onChapterSortToggle = onSortToggle,
                                )
                            },
                        )

                        if (isError) BookInfoErrorTips(text = errorText, onRetry = onRetry)
                    }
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
        modifier =
            Modifier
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
        modifier =
            Modifier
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
    chapterDescending: Boolean,
    onMoreTabSelect: (Int) -> Unit,
    onChapterTabSelect: (Int) -> Unit,
    onChapterSortToggle: () -> Unit,
) {
    val hasMoreTabs = moreTabLabels.isNotEmpty()
    val hasChapterTabs = chapterTabLabels.isNotEmpty()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        if (hasMoreTabs && hasChapterTabs) {
            BookTabRow(labels = moreTabLabels, selectedIndex = moreTabSelected, onSelect = onMoreTabSelect)
        }
        if (hasChapterTabs) {
            ComicTabRowWithSort(
                labels = chapterTabLabels,
                selectedIndex = chapterTabSelected,
                onSelect = onChapterTabSelect,
                chapterDescending = chapterDescending,
                onChapterSortToggle = onChapterSortToggle,
            )
        } else if (hasMoreTabs) {
            ComicTabRowWithSort(
                labels = moreTabLabels,
                selectedIndex = moreTabSelected,
                onSelect = onMoreTabSelect,
                chapterDescending = chapterDescending,
                onChapterSortToggle = onChapterSortToggle,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.book_comic_sort_title),
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ChapterSortButton(chapterDescending, onChapterSortToggle)
            }
        }
    }
}

@Composable
private fun ComicTabRowWithSort(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    chapterDescending: Boolean,
    onChapterSortToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookTabRow(
            labels = labels,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = Modifier.weight(1f),
        )
        ChapterSortButton(chapterDescending, onChapterSortToggle)
    }
}

@Composable
private fun ChapterSortButton(
    descending: Boolean,
    onToggle: () -> Unit,
) {
    val description =
        stringResource(
            if (descending) R.string.book_chapter_sort_asc else R.string.book_chapter_sort_desc,
        )
    SortDirectionButton(
        descending = descending,
        description = description,
        onClick = onToggle,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicChapterBox(
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    onRetry: () -> Unit,
    chapters: List<ComicChapterResult>,
    readChapter: String?,
    cachedChapterIds: Set<String> = emptySet(),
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
                        state =
                            ChapterItemState(
                                name = chapter.name,
                                time = chapter.datetimeCreated.orEmpty(),
                                isRead = readChapter != null && chapter.name == readChapter,
                                isCached = chapter.uuid != null && chapter.uuid in cachedChapterIds,
                                showBottomDivider = index == chapters.lastIndex,
                            ),
                        onClick = { onChapterClick(chapter) },
                    )
                }
            }
        }
        if (isError) BookInfoErrorTips(text = errorText, onRetry = onRetry)
    }
}
