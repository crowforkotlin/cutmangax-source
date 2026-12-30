package com.crow.module_book.reader.canvas

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.reader.chrome.pagedReadPercent
import com.crow.module_book.reader.chrome.stripReadPercent
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.module_book.ui.viewmodel.ComicViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.crow.mangax.R as mangaR

/**
 * 漫画阅读器底层画布（纯 Compose 实现）。
 *
 * 按当前 [readingMode] 在竖向连续/经典 (`LazyColumn`)、竖向翻页 (`VerticalPager`)、
 * 横向单页/双列 (`HorizontalPager`) 之间无缝切换，共享同一份章节数据源与进度锚点。
 */
@Composable
fun ComicReaderCanvas(
    chapters: List<Pair<Int, ReaderContent>>,
    activeChapterId: Int,
    readingMode: Int,
    firstPageAlone: Boolean,
    areaMode: Int,
    areaRatio: Int,
    areaAnimation: Boolean,
    scrollMode: Int,
    scrollValue: Int,
    prefetchCount: Int,
    adjacentError: ComicViewModel.AdjacentChapterError?,
    initialRestore: Pair<Int, Int>?,
    actions: ComicCanvasActions,
    onToggleChrome: () -> Unit,
    onProgressChanged: (chapterId: Int, pagePos: Int, offsetPx: Int, percent: Int?) -> Unit,
    onNearBoundary: (isForward: Boolean, itemIndex: Int, totalItems: Int) -> Unit,
    onRetryAdjacent: (uuid: String, isNext: Boolean) -> Unit,
    onLoadStandardChapter: (uuid: String, isNext: Boolean) -> Unit,
    onRestoreConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    canHandleTap: (Offset) -> Boolean = { true },
) {
    val context = LocalContext.current
    var anchorChapterId by remember { mutableIntStateOf(activeChapterId) }
    var anchorPagePos by remember { mutableIntStateOf(1) }

    val latestToggleChrome by rememberUpdatedState(onToggleChrome)
    val latestProgress by rememberUpdatedState(onProgressChanged)
    val latestNearBoundary by rememberUpdatedState(onNearBoundary)
    val latestAreaMode by rememberUpdatedState(areaMode)
    val latestAreaRatio by rememberUpdatedState(areaRatio)
    val latestReadingMode by rememberUpdatedState(readingMode)
    val latestCanHandleTap by rememberUpdatedState(canHandleTap)

    LaunchedEffect(activeChapterId) {
        if (anchorChapterId == 0 && activeChapterId != 0) {
            anchorChapterId = activeChapterId
        }
    }

    val isStrip = readingMode == ComicCategories.READER_MODE_STRIPT
    val isStandard = readingMode == ComicCategories.READER_MODE_STANDARD
    val isVerticalPager =
        readingMode == ComicCategories.READER_MODE_PAGE_VERTICAL_TTB ||
            readingMode == ComicCategories.READER_MODE_PAGE_VERTICAL_BTT
    val isDouble =
        readingMode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR ||
            readingMode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL
    val isReverse =
        readingMode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL ||
            readingMode == ComicCategories.READER_MODE_PAGE_VERTICAL_BTT ||
            readingMode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL

    val items =
        remember(
            chapters,
            activeChapterId,
            readingMode,
            firstPageAlone,
            adjacentError,
        ) {
            when {
                isStrip -> buildStripItems(context, chapters, adjacentError)
                isStandard -> buildStandardItems(context, chapters, activeChapterId)
                isDouble -> buildDoubleItems(context, chapters, isReverse, firstPageAlone, adjacentError)
                else -> buildPagerItems(context, chapters, isReverse, isVerticalPager, adjacentError)
            }
        }
    val chapterTotals =
        remember(chapters) {
            chapters.associate { (chapterId, content) -> chapterId to content.mPages.size }
        }

    if (items.isEmpty()) {
        Box(modifier = modifier.fillMaxSize())
        return
    }

    val handleTap: (Offset, IntSize) -> Unit = { tapOffset, viewportSize ->
        if (!latestCanHandleTap(tapOffset)) {
            // 控件栏（顶栏/底栏）处于展开态且命中了面板矩形时，忽略背景透传点击
        } else {
            when (
                resolveTapAction(
                    x = tapOffset.x,
                    y = tapOffset.y,
                    width = viewportSize.width,
                    height = viewportSize.height,
                    readingMode = latestReadingMode,
                    areaMode = latestAreaMode,
                    areaRatio = latestAreaRatio,
                )
            ) {
                ComicTapAction.TOGGLE_CHROME -> latestToggleChrome()
                ComicTapAction.PREV -> actions.turnPage?.invoke(false)
                ComicTapAction.NEXT -> actions.turnPage?.invoke(true)
            }
        }
    }

    if (isStrip || isStandard) {
        key(isStandard) {
            ComicStripCanvas(
                items = items,
                chapterTotals = chapterTotals,
                isStandard = isStandard,
                anchorChapterId = anchorChapterId,
                anchorPagePos = anchorPagePos,
                areaAnimation = areaAnimation,
                scrollMode = scrollMode,
                scrollValue = scrollValue,
                prefetchCount = prefetchCount,
                initialRestore = initialRestore,
                actions = actions,
                onTap = handleTap,
                onProgress = { chapterId, pagePos, offsetPx, percent ->
                    anchorChapterId = chapterId
                    anchorPagePos = pagePos
                    latestProgress(chapterId, pagePos, offsetPx, percent)
                },
                onNearBoundary = { isForward, idx, total ->
                    if (!isStandard) latestNearBoundary(isForward, idx, total)
                },
                onRetryAdjacent = onRetryAdjacent,
                onLoadStandardChapter = onLoadStandardChapter,
                onRestoreConsumed = onRestoreConsumed,
                modifier = modifier,
            )
        }
    } else {
        key(readingMode, firstPageAlone) {
            ComicPagedCanvas(
                items = items,
                chapterTotals = chapterTotals,
                isVertical = isVerticalPager,
                reverse = isReverse,
                anchorChapterId = anchorChapterId,
                anchorPagePos = anchorPagePos,
                areaAnimation = areaAnimation,
                prefetchCount = prefetchCount,
                initialRestore = initialRestore,
                actions = actions,
                onTap = handleTap,
                onProgress = { chapterId, pagePos, percent ->
                    anchorChapterId = chapterId
                    anchorPagePos = pagePos
                    latestProgress(chapterId, pagePos, 0, percent)
                },
                onNearBoundary = { isForward, idx, total ->
                    latestNearBoundary(isForward, idx, total)
                },
                onRetryAdjacent = onRetryAdjacent,
                onRestoreConsumed = onRestoreConsumed,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ComicStripCanvas(
    items: List<ComicCanvasItem>,
    chapterTotals: Map<Int, Int>,
    isStandard: Boolean,
    anchorChapterId: Int,
    anchorPagePos: Int,
    areaAnimation: Boolean,
    scrollMode: Int,
    scrollValue: Int,
    prefetchCount: Int,
    initialRestore: Pair<Int, Int>?,
    actions: ComicCanvasActions,
    onTap: (Offset, IntSize) -> Unit,
    onProgress: (chapterId: Int, pagePos: Int, offsetPx: Int, percent: Int) -> Unit,
    onNearBoundary: (isForward: Boolean, itemIndex: Int, totalItems: Int) -> Unit,
    onRetryAdjacent: (uuid: String, isNext: Boolean) -> Unit,
    onLoadStandardChapter: (uuid: String, isNext: Boolean) -> Unit,
    onRestoreConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    canHandleTap: (Offset) -> Boolean = { true },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefetchPolicy = remember { ComicAdaptivePrefetchPolicy() }
    val boundaryTracker = remember { AdjacentBoundaryTracker() }
    val progressTracker = remember { ComicCanvasProgressTracker() }
    val resumeGeneration = rememberComicResumeGeneration()
    val itemsIdentity = ComicItemsIdentity(items)
    val viewportAnchor = remember { ComicViewportAnchor() }
    var alignedItems by remember { mutableStateOf(items, referentialEqualityPolicy()) }
    val initialIndex =
        remember {
            val targetPos = initialRestore?.first ?: anchorPagePos
            resolveTargetIndex(items, anchorChapterId, targetPos)
        }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)

    var previousStandardChapter by remember {
        mutableIntStateOf(items.firstOrNull { it is ComicCanvasItem.SinglePage }?.chapterId ?: -1)
    }
    var restoreApplied by remember { mutableStateOf(false) }
    val restore = initialRestore?.takeUnless { restoreApplied }
    val restoreIndex =
        remember(items, restore, anchorChapterId) {
            restore?.let { resolveTargetIndex(items, anchorChapterId, it.first) }
        }
    val targetKey =
        restoreIndex?.let { index ->
            (items[index] as? ComicCanvasItem.SinglePage)?.takeIf { it.pagePos == restore?.first }?.key
        }
    var targetHeight by remember(targetKey) { mutableIntStateOf(0) }
    var navigated by remember { mutableStateOf(false) }

    // 占位图只有半屏，直接套用长图偏移会滚到后面几页。先显示目标页，等正文测量后再定位。
    LaunchedEffect(itemsIdentity, initialRestore, restoreIndex) {
        val head = items.firstOrNull { it is ComicCanvasItem.SinglePage }
        if (restore != null && restoreIndex != null) {
            alignedItems = items
            listState.scrollToItem(restoreIndex)
            if (targetKey != null && restore.second < 0) {
                val offset =
                    snapshotFlow {
                        stripRestoreOffset(restore.second, targetHeight, navigated || listState.isScrollInProgress)
                    }.filterNotNull().first()
                if (offset > 0) listState.scrollToItem(restoreIndex, offset)
            }
            restoreApplied = true
            onRestoreConsumed()
            if (head != null) previousStandardChapter = head.chapterId
            return@LaunchedEffect
        } else if (isStandard && head != null && previousStandardChapter != -1 &&
            head.chapterId != previousStandardChapter
        ) {
            listState.requestScrollToItem(resolveTargetIndex(items, head.chapterId, 1))
        } else if (!isStandard && alignedItems !== items) {
            // 优先采用仍属于旧列表的实时布局，避免滚动中使用过时的偏移。
            val current = listState.firstVisibleItemIndex
            val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current }
            if (visible != null && comicLayoutKeyMatches(alignedItems, current, visible.key)) {
                (visible.key as? String)?.let { viewportAnchor.record(it, listState.firstVisibleItemScrollOffset) }
            }
            val target = resolveComicAnchorIndex(items, viewportAnchor.key, current)
            if (target != null && target != current) {
                listState.requestScrollToItem(target, viewportAnchor.offset)
            }
        }
        alignedItems = items
        if (head != null) previousStandardChapter = head.chapterId
    }

    // 注册滑块跳页与区域/音量键翻页入口
    LaunchedEffect(listState, itemsIdentity, scrollMode, scrollValue, areaAnimation) {
        actions.seekToPage = { page1Based ->
            navigated = true
            val currentItems = items
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            val centerInfo =
                if (visible.isNotEmpty()) {
                    val mid = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                    visible.minByOrNull { abs((it.offset + it.size / 2) - mid) } ?: visible.firstOrNull()
                } else {
                    null
                }
            val centerIdx = centerInfo?.index ?: listState.firstVisibleItemIndex
            val currentChapterId = currentItems.getOrNull(centerIdx)?.chapterId ?: anchorChapterId
            val targetIdx = resolveTargetIndex(currentItems, currentChapterId, page1Based)
            scope.launch { listState.scrollToItem(targetIdx) }
        }

        actions.turnPage = { forward ->
            navigated = true
            val layoutInfo = listState.layoutInfo
            val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
            scope.launch {
                when (scrollMode) {
                    ComicCategories.SCROLL_CUSTOM -> {
                        val delta = if (forward) scrollValue.toFloat() else -scrollValue.toFloat()
                        if (areaAnimation) listState.animateScrollBy(delta) else listState.scrollBy(delta)
                    }
                    ComicCategories.SCROLL_HALF -> {
                        val delta = (viewportHeight shr 1).toFloat().let { if (forward) it else -it }
                        if (areaAnimation) listState.animateScrollBy(delta) else listState.scrollBy(delta)
                    }
                    ComicCategories.PAGE -> {
                        val visible = layoutInfo.visibleItemsInfo
                        val centerInfo =
                            if (visible.isNotEmpty()) {
                                val mid = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                                visible.minByOrNull { abs((it.offset + it.size / 2) - mid) } ?: visible.firstOrNull()
                            } else {
                                null
                            }
                        val centerIdx = centerInfo?.index ?: listState.firstVisibleItemIndex
                        val target =
                            (if (forward) centerIdx + 1 else centerIdx - 1)
                                .coerceIn(0, items.lastIndex)
                        if (areaAnimation) listState.animateScrollToItem(target) else listState.scrollToItem(target)
                    }
                }
            }
        }
    }

    // 监听视口中心页、回写阅读进度、预取前后图片并在边界预加载上一章/下一章
    LaunchedEffect(listState, itemsIdentity, prefetchCount, restore, resumeGeneration) {
        prefetchPolicy.resetForListRestart()
        if (prefetchCount <= 0) clearComicImagePrefetches()
        // 占位布局和目标页顶端都是过渡状态，不能覆盖上次保存的页内位置。
        if (restore != null) return@LaunchedEffect
        boundaryTracker.onListRestart()
        var lastCenterIndex = -1
        var lastFirstIndex = -1
        var lastFirstOffset = -1
        var settleScheduled = false
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            // 对齐完成前不把新列表的旧下标回写为阅读位置。
            if (alignedItems !== items) return@snapshotFlow null
            // 列表替换后首帧可能仍持有旧布局索引，逐项核对可见条目键，不一致就跳过该帧等待新布局。
            if (visible.isEmpty() || visible.any { info -> !comicLayoutKeyMatches(items, info.index, info.key) }) {
                null
            } else {
                val firstVisibleIndex = listState.firstVisibleItemIndex
                // visible 已非空，用 first() 兜底可保证 firstInfo 非空，避免恒假的空判断警告。
                val firstInfo = visible.firstOrNull { it.index == firstVisibleIndex } ?: visible.first()
                val topItem = items.getOrNull(firstInfo.index)
                if (topItem == null) {
                    null
                } else {
                    val mid = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                    val centerInfo = visible.minByOrNull { abs((it.offset + it.size / 2) - mid) } ?: visible.first()
                    // 反向找同话最后一张实际进入视口的正文图，排除起点在视口下沿之外或非正文的条目。
                    // 用 lastOrNull 直接逆序查找，避免 asReversed() 产生额外的反向包装对象分配。
                    val lastVisible =
                        visible.lastOrNull { info ->
                            info.offset < layoutInfo.viewportEndOffset &&
                                (items.getOrNull(info.index) as? ComicCanvasItem.SinglePage)
                                    ?.chapterId == topItem.chapterId
                        }
                    val lastVisibleItem =
                        lastVisible?.let { items.getOrNull(it.index) as? ComicCanvasItem.SinglePage }
                    val totalPages = chapterTotals[topItem.chapterId] ?: 0
                    val percent =
                        if (lastVisible != null && lastVisibleItem != null) {
                            stripReadPercent(
                                pagePos = lastVisibleItem.pagePos,
                                pageOffset = lastVisible.offset,
                                pageSize = lastVisible.size,
                                viewportEndOffset = layoutInfo.viewportEndOffset,
                                totalPages = totalPages,
                            )
                        } else {
                            stripBoundaryPercent(topItem, totalPages)
                        }
                    StripLayoutState(
                        centerIndex = centerInfo.index,
                        firstIndex = firstInfo.index,
                        firstOffset = listState.firstVisibleItemScrollOffset,
                        chapterId = topItem.chapterId,
                        pagePos = topItem.pagePos,
                        percent = percent,
                    )
                }
            }
        }.distinctUntilChanged()
            .collect { state ->
                if (state == null) return@collect
                items.getOrNull(state.firstIndex)?.let { viewportAnchor.record(it.key, state.firstOffset) }
                if (progressTracker.update(state.chapterId, state.pagePos, -state.firstOffset, state.percent)) {
                    onProgress(state.chapterId, state.pagePos, -state.firstOffset, state.percent)
                }
                val movedForward =
                    when {
                        lastFirstIndex == -1 -> prefetchPolicy.recentDirectionForward
                        state.firstIndex != lastFirstIndex -> state.firstIndex > lastFirstIndex
                        else -> state.firstOffset >= lastFirstOffset
                    }
                val centerChanged = state.centerIndex != lastCenterIndex
                // 条漫像素偏移只回写进度；只有中心条目变化或列表重启首采样才查键并判断边界。
                if (centerChanged || boundaryTracker.needsBaseline) {
                    // 新列表首个有效中心采样沿用最近阅读方向预热，不再受基线阶段限制。
                    if (centerChanged) {
                        prefetchComicImages(context, items, state.centerIndex, prefetchCount, movedForward, prefetchPolicy)
                    }
                    val anchorKey = items.getOrNull(state.centerIndex)?.key
                    val trigger =
                        boundaryTracker.onAnchorSample(anchorKey, state.centerIndex, movedForward) { forward ->
                            isNearComicListEdge(items, state.centerIndex, forward)
                        }
                    if (trigger != null) {
                        onNearBoundary(trigger, state.centerIndex, items.size)
                    }
                    if (boundaryTracker.isBaselineOnly && !settleScheduled) {
                        settleScheduled = true
                        launch {
                            withFrameNanos { }
                            boundaryTracker.releaseBaseline()
                            settleScheduled = false
                        }
                    }
                    if (boundaryTracker.hasPendingInitialForward) {
                        val nearForward = isNearComicListEdge(items, state.centerIndex, isForward = true)
                        if (boundaryTracker.consumeInitialForward(nearForward)) {
                            onNearBoundary(true, state.centerIndex, items.size)
                        }
                    }
                }
                lastCenterIndex = state.centerIndex
                lastFirstIndex = state.firstIndex
                lastFirstOffset = state.firstOffset
            }
    }

    ComicZoomableViewport(
        resetKey = Unit,
        axis = ZoomViewportAxis.VERTICAL_STRIP,
        onTap = onTap,
        onVerticalScrollOverflow = { overflowY ->
            scope.launch { listState.scrollBy(-overflowY) }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(
                items = items,
                key = { it.key },
                contentType = {
                    when (it) {
                        is ComicCanvasItem.SinglePage -> 0
                        is ComicCanvasItem.StripBanner -> 1
                        is ComicCanvasItem.StandardNavCard -> 2
                        else -> 3
                    }
                },
            ) { item ->
                when (item) {
                    is ComicCanvasItem.SinglePage ->
                        ComicSinglePageView(
                            rawUrl = item.content.mImageUrl,
                            fitWidth = true,
                            onImageHeight = if (item.key == targetKey) { height -> targetHeight = height } else null,
                        )
                    is ComicCanvasItem.StripBanner ->
                        StripBannerItem(
                            item = item,
                            onRetry = {
                                item.retryUuid?.let { uuid ->
                                    onRetryAdjacent(uuid, item.retryIsNext)
                                }
                            },
                        )
                    is ComicCanvasItem.StandardNavCard ->
                        StandardNavCardItem(
                            item = item,
                            onClick = {
                                if (item.targetUuid.isNotEmpty()) {
                                    onLoadStandardChapter(item.targetUuid, item.isNext)
                                }
                            },
                        )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun ComicPagedCanvas(
    items: List<ComicCanvasItem>,
    chapterTotals: Map<Int, Int>,
    isVertical: Boolean,
    reverse: Boolean,
    anchorChapterId: Int,
    anchorPagePos: Int,
    areaAnimation: Boolean,
    prefetchCount: Int,
    initialRestore: Pair<Int, Int>?,
    actions: ComicCanvasActions,
    onTap: (Offset, IntSize) -> Unit,
    onProgress: (chapterId: Int, pagePos: Int, percent: Int?) -> Unit,
    onNearBoundary: (isForward: Boolean, itemIndex: Int, totalItems: Int) -> Unit,
    onRetryAdjacent: (uuid: String, isNext: Boolean) -> Unit,
    onRestoreConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    canHandleTap: (Offset) -> Boolean = { true },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefetchPolicy = remember { ComicAdaptivePrefetchPolicy() }
    val boundaryTracker = remember { AdjacentBoundaryTracker() }
    val progressTracker = remember { ComicCanvasProgressTracker() }
    val resumeGeneration = rememberComicResumeGeneration()
    val itemsIdentity = ComicItemsIdentity(items)
    val viewportAnchor = remember { ComicViewportAnchor() }
    var alignedItems by remember { mutableStateOf(items, referentialEqualityPolicy()) }
    val initialIndex =
        remember {
            val targetPos = initialRestore?.first ?: anchorPagePos
            resolveTargetIndex(items, anchorChapterId, targetPos)
        }
    val pagerState =
        rememberPagerState(
            initialPage = initialIndex,
            pageCount = { items.size },
        )

    var restoreApplied by remember { mutableStateOf(false) }

    LaunchedEffect(itemsIdentity, initialRestore) {
        if (initialRestore != null && !restoreApplied) {
            alignedItems = items
            val targetIdx = resolveTargetIndex(items, anchorChapterId, initialRestore.first)
            pagerState.scrollToPage(targetIdx)
            restoreApplied = true
            onRestoreConsumed()
            return@LaunchedEffect
        } else if (alignedItems !== items) {
            val current = pagerState.currentPage
            val visible = pagerState.layoutInfo.visiblePagesInfo.firstOrNull { it.index == current }
            if (visible != null && comicLayoutKeyMatches(alignedItems, current, visible.key)) {
                (visible.key as? String)?.let { viewportAnchor.record(it, fraction = pagerState.currentPageOffsetFraction) }
            }
            val target = resolveComicAnchorIndex(items, viewportAnchor.key, current)
            // 只在绝对下标确实改变时滚动，避免打断正常翻页。
            if (target != null && target != current) {
                pagerState.requestScrollToPage(target, pageOffsetFraction = viewportAnchor.fraction)
            }
        }
        alignedItems = items
    }

    LaunchedEffect(pagerState, itemsIdentity, areaAnimation) {
        actions.seekToPage = { page1Based ->
            val currentChapterId = items.getOrNull(pagerState.currentPage)?.chapterId ?: anchorChapterId
            val targetIdx = resolveTargetIndex(items, currentChapterId, page1Based)
            scope.launch { pagerState.scrollToPage(targetIdx) }
        }
        actions.turnPage = { forward ->
            val target =
                (if (forward) pagerState.currentPage + 1 else pagerState.currentPage - 1)
                    .coerceIn(0, items.lastIndex)
            scope.launch {
                if (areaAnimation) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState, itemsIdentity, prefetchCount, resumeGeneration) {
        prefetchPolicy.resetForListRestart()
        if (prefetchCount <= 0) clearComicImagePrefetches()
        boundaryTracker.onListRestart()
        var lastPage = -1
        var hasValidCenterSample = false
        var restoreSettled = initialRestore == null || restoreApplied
        var settleScheduled = false
        snapshotFlow {
            val page = pagerState.currentPage
            // 列表替换时索引可能已更新而布局仍属于旧条目，等键匹配后才报告进度。
            val matches =
                pagerState.layoutInfo.visiblePagesInfo.any {
                    it.index == page && comicLayoutKeyMatches(items, page, it.key)
                }
            when {
                alignedItems !== items || !matches -> Int.MIN_VALUE
                initialRestore != null && !restoreApplied -> -(page + 1)
                else -> page + 1
            }
        }.filter { it != Int.MIN_VALUE }
            .distinctUntilChanged()
            .collect { sample ->
                val pageIdx = if (sample < 0) -sample - 1 else sample - 1
                val restored = sample > 0
                val item = items.getOrNull(pageIdx) ?: return@collect
                viewportAnchor.record(item.key, fraction = pagerState.currentPageOffsetFraction)
                val pageChanged = pageIdx != lastPage
                // 列表重启或恢复完成后的首个有效中心采样沿用最近阅读方向预热。
                val isForward =
                    if (!hasValidCenterSample) {
                        prefetchPolicy.recentDirectionForward
                    } else {
                        pageIdx >= lastPage
                    }
                val anchorKey = item.key
                if ((pageChanged || !hasValidCenterSample) && (initialRestore == null || restored)) {
                    val totalPages = chapterTotals[item.chapterId] ?: 0
                    val percent =
                        when (item) {
                            is ComicCanvasItem.SinglePage ->
                                pagedReadPercent(
                                    pagePos = item.pagePos,
                                    lastActualPagePos = 0,
                                    totalPages = totalPages,
                                )
                            is ComicCanvasItem.DoubleSpread -> {
                                val lastActualPagePos =
                                    item.pages
                                        .lastOrNull()
                                        ?.mChapterPagePos
                                        ?.plus(1) ?: 0
                                pagedReadPercent(
                                    pagePos = item.pagePos,
                                    lastActualPagePos = lastActualPagePos,
                                    totalPages = totalPages,
                                )
                            }
                            else -> null
                        }
                    if (progressTracker.update(item.chapterId, item.pagePos, 0, percent)) {
                        onProgress(item.chapterId, item.pagePos, percent)
                    }
                }
                val restoreReady = initialRestore == null || restored
                if (!restoreReady) {
                    // 恢复滚动尚未落定，只更新基线，不触发预取或边界加载。
                    boundaryTracker.holdBaseline()
                    boundaryTracker.onAnchorSample(anchorKey, pageIdx, isForward) { false }
                    if (!settleScheduled) {
                        settleScheduled = true
                        launch {
                            withFrameNanos { }
                            boundaryTracker.releaseBaseline()
                            settleScheduled = false
                        }
                    }
                    lastPage = pageIdx
                    return@collect
                }
                val restoreJustSettled = !restoreSettled
                if (restoreJustSettled) boundaryTracker.holdBaseline()
                // 翻页或恢复落定即更新自适应窗口，首个有效采样不再因基线阶段跳过预取。
                if (pageChanged || restoreJustSettled) {
                    prefetchComicImages(context, items, pageIdx, prefetchCount, isForward, prefetchPolicy)
                }
                val trigger =
                    boundaryTracker.onAnchorSample(anchorKey, pageIdx, isForward) { forward ->
                        isNearComicListEdge(items, pageIdx, forward)
                    }
                if (trigger != null) {
                    onNearBoundary(trigger, pageIdx, items.size)
                }
                if (restoreJustSettled) {
                    restoreSettled = true
                    boundaryTracker.releaseBaseline()
                } else if (boundaryTracker.isBaselineOnly && !settleScheduled) {
                    settleScheduled = true
                    launch {
                        withFrameNanos { }
                        boundaryTracker.releaseBaseline()
                        settleScheduled = false
                    }
                }
                if (boundaryTracker.hasPendingInitialForward) {
                    val nearForward = isNearComicListEdge(items, pageIdx, isForward = true)
                    if (boundaryTracker.consumeInitialForward(nearForward)) {
                        onNearBoundary(true, pageIdx, items.size)
                    }
                }
                lastPage = pageIdx
                hasValidCenterSample = true
            }
    }

    val zoomAxis = if (isVertical) ZoomViewportAxis.VERTICAL_PAGER else ZoomViewportAxis.HORIZONTAL_PAGER
    // 离屏只保留 1 页完整解码，关闭预取时为 0，当前可见页不受该上限影响。
    val beyondCount = prefetchCount.coerceIn(0, 1)

    if (isVertical) {
        VerticalPager(
            state = pagerState,
            reverseLayout = reverse,
            beyondViewportPageCount = beyondCount,
            key = { index -> items.getOrNull(index)?.key ?: "v_$index" },
            modifier = modifier.fillMaxSize(),
        ) { pageIdx ->
            val item = items[pageIdx]
            ComicZoomableViewport(
                resetKey = Pair(item.key, pagerState.settledPage),
                axis = zoomAxis,
                onTap = onTap,
            ) {
                PagerItemContent(item = item, onRetryAdjacent = onRetryAdjacent)
            }
        }
    } else {
        HorizontalPager(
            state = pagerState,
            reverseLayout = reverse,
            beyondViewportPageCount = beyondCount,
            key = { index -> items.getOrNull(index)?.key ?: "h_$index" },
            modifier = modifier.fillMaxSize(),
        ) { pageIdx ->
            val item = items[pageIdx]
            ComicZoomableViewport(
                resetKey = Pair(item.key, pagerState.settledPage),
                axis = zoomAxis,
                onTap = onTap,
            ) {
                PagerItemContent(item = item, onRetryAdjacent = onRetryAdjacent)
            }
        }
    }
}

@Composable
private fun PagerItemContent(
    item: ComicCanvasItem,
    onRetryAdjacent: (uuid: String, isNext: Boolean) -> Unit,
) {
    when (item) {
        is ComicCanvasItem.SinglePage ->
            ComicSinglePageView(
                rawUrl = item.content.mImageUrl,
                fitWidth = false,
            )
        is ComicCanvasItem.DoubleSpread ->
            ComicDoubleSpreadView(
                pages = item.pages,
                reverse = item.reverse,
                pagePos = item.pagePos,
            )
        is ComicCanvasItem.PagerTransition ->
            PagerTransitionPage(
                item = item,
                onRetry = onRetryAdjacent,
            )
        else -> Unit
    }
}

@Composable
private fun StripBannerItem(
    item: ComicCanvasItem.StripBanner,
    onRetry: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(112.dp)
                .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.isError && !item.retryUuid.isNullOrEmpty() -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(mangaR.string.mangax_loading_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = onRetry) {
                        Text(
                            text = stringResource(mangaR.string.mangax_retry),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            item.isLoading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                    )
                    Text(
                        text = item.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                Text(
                    text = item.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun StandardNavCardItem(
    item: ComicCanvasItem.StandardNavCard,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (item.targetUuid.isNotEmpty()) {
            FilledTonalButton(onClick = onClick) {
                Text(
                    text = item.label,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PagerTransitionPage(
    item: ComicCanvasItem.PagerTransition,
    onRetry: (uuid: String, isNext: Boolean) -> Unit,
) {
    if (item.isVertical) {
        Column(modifier = Modifier.fillMaxSize()) {
            TransitionHalfSlot(
                label = item.firstLabel,
                isLoading = item.firstIsLoading,
                retryUuid = item.firstRetryUuid,
                onRetry = {
                    item.firstRetryUuid?.let { onRetry(it, item.firstRetryIsNext) }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TransitionHalfSlot(
                label = item.secondLabel,
                isLoading = item.secondIsLoading,
                retryUuid = item.secondRetryUuid,
                onRetry = {
                    item.secondRetryUuid?.let { onRetry(it, item.secondRetryIsNext) }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    } else {
        Row(modifier = Modifier.fillMaxSize()) {
            TransitionHalfSlot(
                label = item.firstLabel,
                isLoading = item.firstIsLoading,
                retryUuid = item.firstRetryUuid,
                onRetry = {
                    item.firstRetryUuid?.let { onRetry(it, item.firstRetryIsNext) }
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TransitionHalfSlot(
                label = item.secondLabel,
                isLoading = item.secondIsLoading,
                retryUuid = item.secondRetryUuid,
                onRetry = {
                    item.secondRetryUuid?.let { onRetry(it, item.secondRetryIsNext) }
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun TransitionHalfSlot(
    label: String,
    isLoading: Boolean,
    retryUuid: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !retryUuid.isNullOrEmpty() && label.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(mangaR.string.mangax_loading_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = onRetry) {
                        Text(
                            text = stringResource(mangaR.string.mangax_retry),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            isLoading -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 顶边锚在章节尾卡时末页已滚出视口仍保持 100；头卡/前置卡尚未看到正文记 0。 */
private fun stripBoundaryPercent(
    item: ComicCanvasItem,
    totalPages: Int,
): Int {
    if (totalPages <= 0) return 0
    return when {
        item is ComicCanvasItem.StripBanner &&
            (item.key.startsWith("strip_end_") || item.key.startsWith("strip_tail_")) -> 100
        item is ComicCanvasItem.StandardNavCard && item.isNext -> 100
        else -> 0
    }
}

private data class StripLayoutState(
    val centerIndex: Int,
    val firstIndex: Int,
    val firstOffset: Int,
    val chapterId: Int,
    val pagePos: Int,
    val percent: Int,
)

@Composable
private fun rememberComicResumeGeneration(): Int {
    val owner = LocalLifecycleOwner.current
    var generation by remember(owner) { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) generation++
            }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return generation
}
