package com.crow.module_book.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.DetailCoverAndMeta
import com.crow.mangax.ui.compose.DetailDisplayActions
import com.crow.mangax.ui.compose.DetailKind
import com.crow.mangax.ui.compose.LoadingDetailSkeleton
import com.crow.mangax.ui.compose.LocalDetailViewportHeight
import com.crow.mangax.ui.compose.LocalEmbeddedDetail
import com.crow.mangax.ui.compose.detailColumnCount
import com.crow.mangax.ui.compose.rememberDetailDisplayState
import com.crow.mangax.ui.compose.resolveDetailPaneLayout
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.base.R as baseR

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
    initialLoading: Boolean,
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    coverState: BookCoverState,
    metaState: BookMetaState,
    actionState: BookActionState,
    descState: BookDescState,
    /** 点简介里的 tag：跳分类结果页（旧 View 宿主不传，默认不响应） */
    onThemeClick: (String) -> Unit = {},
    chapterTabLabels: List<String>,
    chapterTabSelected: Int,
    pageSlideRevision: Int = 0,
    volumes: List<NovelChapterResult>,
    readVolumeId: String?,
    cachedVolumeIds: Set<String> = emptySet(),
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
    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(title = title, onBack = onBack)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val viewportHeight = maxHeight
            val pane =
                resolveDetailPaneLayout(maxWidth.value, viewportHeight.value, LocalDensity.current.fontScale, LocalEmbeddedDetail.current)
            val isWide = pane.wide
            val density = LocalDensity.current
            // 排序与布局偏好交给共享显示状态持久化，页面只观察当前值并转发切换动作
            val displayState = rememberDetailDisplayState(DetailKind.NOVEL)
            val grid = displayState.grid
            val descending = displayState.descending
            val viewport = remember(listState) { DetailViewportLayout() }
            // 逆序只生成显示用视图，不复制原列表，也不改动阅读器顺序、缓存或网络数据
            val displayVolumes =
                remember(volumes, descending) {
                    if (descending) volumes.asReversed() else volumes
                }

            val slide =
                rememberDetailChapterSlide(
                    DetailChapterPageKey("novel", 0, chapterTabSelected),
                    pageSlideRevision,
                    displayVolumes.size,
                    grid,
                    descending,
                ) { index ->
                    displayVolumes[index].let { volume ->
                        ChapterItemState(
                            name = volume.name,
                            time = "--",
                            isRead = readVolumeId != null && volume.id == readVolumeId,
                            isCached = volume.id != null && volume.id in cachedVolumeIds,
                            showBottomDivider = index == displayVolumes.lastIndex,
                        )
                    }
                }
            CompositionLocalProvider(LocalDetailViewportHeight provides viewportHeight) {
                if (initialLoading) {
                    LoadingDetailSkeleton()
                    return@CompositionLocalProvider
                }

                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(pane.gap.dp)) {
                        Column(
                            modifier =
                                Modifier
                                    .width(pane.sidebarWidth.dp)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                        ) {
                            NovelCoverAndMeta(coverState, metaState, onCoverClick)
                            // 宽屏也是按钮紧跟封面、简介在后
                            NovelActionRow(actionState, onCollect, onDownload, onComment, onReadNow)
                            BookDescBlock(
                                state = descState,
                                onThemeClick = onThemeClick,
                                modifier =
                                    Modifier.padding(
                                        horizontal = dimensionResource(baseR.dimen.base_dp10),
                                        vertical = dimensionResource(baseR.dimen.base_dp5),
                                    ),
                            )
                        }
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            NovelTabRow(
                                chapterTabLabels = chapterTabLabels,
                                chapterTabSelected = chapterTabSelected,
                                onChapterTabSelect = onChapterTabSelect,
                                descending = descending,
                                grid = grid,
                                onToggleSort = {
                                    displayState.toggleSort()
                                    if (displayVolumes.isNotEmpty()) listState.requestScrollToItem(0)
                                },
                                onToggleGrid = {
                                    // 切换前先按首个可见章节定位，列数变化后仍停在原处
                                    listState.requestDetailGridAnchor(grid, displayVolumes.size, density, hasError = isError)
                                    displayState.toggleGrid()
                                },
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                NovelVolumeBox(
                                    viewport = viewport,
                                    isRefreshing = isRefreshing,
                                    isError = isError,
                                    errorText = errorText,
                                    onRetry = onRetry,
                                    volumes = displayVolumes,
                                    slide = slide,
                                    readVolumeId = readVolumeId,
                                    cachedVolumeIds = cachedVolumeIds,
                                    grid = grid,
                                    listState = listState,
                                    onRefresh = onRefresh,
                                    onVolumeClick = onVolumeClick,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                } else {
                    // 两层吸附：按钮先钉住，标签到按钮下方后钉住（见 BookPinnedStack）
                    val pinnedState = rememberBookPinnedStackState(viewportHeight)
                    // 一次切换的位移与淡入由外层持有、所有章节条目共用：整块一起动，观感接近容器动画，
                    // 而列表始终在组合里，滚动位置不丢
                    val buttons: @Composable () -> Unit = {
                        NovelActionRow(
                            actionState,
                            onCollect,
                            onDownload,
                            onComment,
                            onReadNow,
                        )
                    }
                    val tabs: @Composable () -> Unit = {
                        NovelTabRow(
                            chapterTabLabels = chapterTabLabels,
                            chapterTabSelected = chapterTabSelected,
                            onChapterTabSelect = onChapterTabSelect,
                            descending = descending,
                            grid = grid,
                            onToggleSort = {
                                displayState.toggleSort()
                                if (displayVolumes.isNotEmpty()) {
                                    listState.requestScrollToItem(
                                        detailChapterHeaderCount(true, isError),
                                        -pinnedState.obstructionHeightPx,
                                    )
                                }
                            },
                            onToggleGrid = {
                                // 窄屏列表含头部条目，需交给吸附状态一并换算位置
                                listState.requestDetailGridAnchor(
                                    grid,
                                    displayVolumes.size,
                                    density,
                                    pinnedState,
                                    hasError = isError,
                                )
                                displayState.toggleGrid()
                            },
                        )
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                // 窄屏内容栏宽度受父布局约束，列数按该栏实际 maxWidth 计算
                                val columns = detailColumnCount(width = maxWidth, grid = grid)
                                PreserveDetailViewport(viewport, listState, true, columns, grid, isError, volumes.size, pinnedState)
                                BookDetailOverscrollBox { listEffect ->
                                    LazyColumn(
                                        state = listState,
                                        overscrollEffect = listEffect,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = dimensionResource(baseR.dimen.base_dp10)),
                                    ) {
                                        item { NovelCoverAndMeta(coverState, metaState, onCoverClick) }
                                        item { BookButtonsSlot(pinnedState) }
                                        item {
                                            BookDescBlock(
                                                state = descState,
                                                onThemeClick = onThemeClick,
                                                modifier =
                                                    Modifier.padding(
                                                        horizontal = dimensionResource(baseR.dimen.base_dp10),
                                                        vertical = dimensionResource(baseR.dimen.base_dp5),
                                                    ),
                                            )
                                        }
                                        item { BookTabsSlot(pinnedState) }
                                        if (isError) item { BookInfoErrorTips(text = errorText, onRetry = onRetry) }
                                        // 切分段标签时卷从侧向滑入：位移挂在行上，不改布局、不丢滚动位置
                                        detailChapterRows(
                                            count = displayVolumes.size,
                                            grid = grid,
                                            columns = columns,
                                            slide = slide,
                                            stateAt = { index ->
                                                val volume = displayVolumes[index]
                                                ChapterItemState(
                                                    name = volume.name,
                                                    // 卷没有发布时间，保留原占位时间 "--"
                                                    time = "--",
                                                    isRead = readVolumeId != null && volume.id == readVolumeId,
                                                    isCached = volume.id != null && volume.id in cachedVolumeIds,
                                                    showBottomDivider = index == displayVolumes.lastIndex,
                                                )
                                            },
                                            onItemClick = { index ->
                                                // 点击始终回传显示列表中的原卷对象，避免反序后丢失原对象身份
                                                onVolumeClick(displayVolumes[index])
                                            },
                                        )
                                    }

                                    BookPinnedStack(
                                        listState = listState,
                                        state = pinnedState,
                                        buttonsSlotIndex = 1,
                                        tabsSlotIndex = 3,
                                        buttons = buttons,
                                        tabs = tabs,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelCoverAndMeta(
    coverState: BookCoverState,
    metaState: BookMetaState,
    onCoverClick: () -> Unit,
) {
    DetailCoverAndMeta(
        modifier =
            Modifier.padding(
                start = dimensionResource(baseR.dimen.base_dp10),
                end = dimensionResource(baseR.dimen.base_dp10),
                top = dimensionResource(baseR.dimen.base_dp5),
            ),
        cover = { modifier -> BookCoverCard(state = coverState, onClick = onCoverClick, modifier = modifier) },
        meta = { BookMetaBlock(state = metaState) },
    )
}

@Composable
private fun NovelActionRow(
    actionState: BookActionState,
    onCollect: () -> Unit,
    onDownload: () -> Unit,
    onComment: () -> Unit,
    onReadNow: () -> Unit,
) {
    BookActionRow(
        state = actionState,
        onCollect = onCollect,
        onDownload = onDownload,
        onComment = onComment,
        onReadNow = onReadNow,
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
private fun NovelTabRow(
    chapterTabLabels: List<String>,
    chapterTabSelected: Int,
    onChapterTabSelect: (Int) -> Unit,
    descending: Boolean,
    grid: Boolean,
    onToggleSort: () -> Unit,
    onToggleGrid: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 标签为空时也要保留控制行，用弹性占位把显示控制推到行尾
            if (chapterTabLabels.isNotEmpty()) {
                BookTabRow(
                    labels = chapterTabLabels,
                    selectedIndex = chapterTabSelected,
                    onSelect = onChapterTabSelect,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            DetailDisplayActions(
                descending = descending,
                grid = grid,
                onToggleSort = onToggleSort,
                onToggleGrid = onToggleGrid,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovelVolumeBox(
    viewport: DetailViewportLayout,
    isRefreshing: Boolean,
    isError: Boolean,
    errorText: String,
    onRetry: () -> Unit,
    volumes: List<NovelChapterResult>,
    slide: DetailChapterSlide,
    readVolumeId: String?,
    cachedVolumeIds: Set<String> = emptySet(),
    grid: Boolean,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onVolumeClick: (NovelChapterResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // 宽屏右栏宽度随左右权重变化，列数按该内容栏实际 maxWidth 计算
        val columns = detailColumnCount(width = maxWidth, grid = grid)
        PreserveDetailViewport(viewport, listState, false, columns, grid, isError, volumes.size)
        Box(modifier = Modifier.fillMaxSize()) {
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
                    if (isError) item { BookInfoErrorTips(text = errorText, onRetry = onRetry) }
                    detailChapterRows(
                        count = volumes.size,
                        grid = grid,
                        columns = columns,
                        slide = slide,
                        stateAt = { index ->
                            val volume = volumes[index]
                            ChapterItemState(
                                name = volume.name,
                                // 卷没有发布时间，保留原占位时间 "--"
                                time = "--",
                                isRead = readVolumeId != null && volume.id == readVolumeId,
                                isCached = volume.id != null && volume.id in cachedVolumeIds,
                                showBottomDivider = index == volumes.lastIndex,
                            )
                        },
                        onItemClick = { index ->
                            // 反序传入的显示列表仍持有原卷对象引用
                            onVolumeClick(volumes[index])
                        },
                    )
                }
            }
        }
    }
}
