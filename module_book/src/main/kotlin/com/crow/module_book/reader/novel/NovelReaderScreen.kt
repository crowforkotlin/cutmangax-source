package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.reader.chrome.ReaderControlsAccessibility
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 小说阅读界面。
 *
 * 滚动与逐页模式共享原文位置和点击分区。翻页距离由实际正文区域决定，
 * 工具栏与正文使用不同的手势处理，避免按钮文字的点击传给翻页区域。
 */
@Composable
fun NovelReaderScreen(
    bookName: String,
    chapterTitle: String,
    chapterIndex: Int,
    chapterCount: Int,
    paragraphs: List<String>,
    loading: Boolean,
    onRetry: () -> Unit,
    tapZones: NovelTapZones,
    typography: NovelTypography,
    palette: NovelPalette,
    isNight: Boolean,
    tapToPage: Boolean,
    /** 翻页距离：0 = 整屏，其余按行数 */
    pageLines: Int,
    onBack: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPrevChapterButton: () -> Unit,
    onNextChapterButton: () -> Unit,
    /** 进度拖动条松手后的统一跳转目标；由 Activity 统一校验并落位 */
    onSeek: (NovelSeekTarget) -> Unit = {},
    /** 是否有可返回的跳转来源；仅跳转后显示顶栏入口，消费后隐藏 */
    returnOriginalAvailable: Boolean = false,
    /** 返回最近一次跳转来源；跨卷加载由 Activity 复用串行链路 */
    onReturnOriginal: () -> Unit = {},
    hasPrevVolume: Boolean,
    hasNextVolume: Boolean,
    onOpenChapters: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleNight: () -> Unit,
    onViewportHeightChanged: (Int) -> Unit,
    /** 把实际使用的翻页像素距离交给 Activity（音量键要用同一份） */
    onScrollDistanceChanged: (Float) -> Unit,
    /** 统一落位回调：章 + 段 + 字符偏移，以及兼容旧进度的条目/页号字段 */
    onPositionSettled: (NovelSettledPosition) -> Unit,
    /** 待恢复的章内位置；非空时由本组件消费并回调整清 */
    restore: NovelRestore? = null,
    onRestoreConsumed: () -> Unit = {},
    /** 逐页模式：正文走 HorizontalPager，滚动模式走 LazyColumn */
    paged: Boolean = false,
    /** 兼容旧调用的初始页号；统一位置存在时优先使用 restore */
    initialPage: Int = 0,
    /** 逐页模式下是否允许分两栏（宽屏才真正生效） */
    dualColumn: Boolean = true,
    dualHalfPage: Boolean = false,
    /** 按章节下标取正文列表引用：逐页模式用它后台预分页与跨章滚动窗口，越界返回空列表 */
    paragraphsFor: (Int) -> List<String> = { index ->
        if (index == chapterIndex) paragraphs else emptyList()
    },
    /** 逐页模式相邻章标题查询：由 Activity 按章节下标读取，避免复制章节列表 */
    chapterTitleFor: (Int) -> String = { chapterTitle },
    /** 逐页模式把「翻一页」注册回 Activity（音量键复用同一条路径） */
    onRegisterKeyHandler: ((Int) -> Unit) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    /** 打开书签面板；仅由当前卷回调触发 */
    onOpenBookmarks: () -> Unit = {},
    onSelectedBookmark: (NovelLocation, String) -> Unit = { _, _ -> },
    timedPageAllowed: Boolean = true,
    /** 自动滚动运行态由上层统一受生命周期与覆盖层控制，默认关闭 */
    autoScrollRunning: Boolean = false,
    onAutoScrollRunningChange: (Boolean) -> Unit = {},
    /** 自动滚动有效移动时的低频阅读会话通知，不承担每帧状态更新 */
    onAutoScrollInteraction: () -> Unit = {},
) {
    var toolbarVisible by remember { mutableStateOf(true) }
    // 正文选区状态只在顶层保留一份，不进入可保存状态，避免正文写入 Bundle。
    val selectedParagraphState = remember { mutableStateOf<NovelParagraphTarget?>(null) }
    val selectedParagraph = selectedParagraphState.value
    val paragraphSelectionActive = selectedParagraph != null
    val latestParagraphSelectionActive by rememberUpdatedState(paragraphSelectionActive)
    val scrollContentKey = remember(paragraphs) { novelContentKey(paragraphs) }
    val onParagraphSelect: (NovelParagraphTarget) -> Unit =
        remember {
            { target ->
                if (target.text.isNotBlank()) selectedParagraphState.value = target
            }
        }
    val onDismissParagraphSelection: () -> Unit =
        remember {
            { selectedParagraphState.value = null }
        }
    // 复用正文内容标识清理选区：切章、同章号切卷或正文替换时关闭弹窗；
    // 仅正文变化会改变标识，重排和换主题不会误关闭。
    LaunchedEffect(chapterIndex, scrollContentKey) {
        selectedParagraphState.value = null
    }
    // 逐页显示状态由正文组件写入，顶栏只读取自己关心的那一小块
    val pagedDisplayState = remember(paged) { NovelPagedDisplayState() }
    var timedRunning by remember { mutableStateOf(false) }
    var timedDialog by remember { mutableStateOf(false) }
    val stopTimed: () -> Unit = {
        timedRunning = false
        timedDialog = false
    }
    var autoScrollSpeed by remember {
        mutableStateOf(NovelAutoScrollSpeed.fromId(ReaderSetting.mNovelAutoScrollMode))
    }
    var autoScrollCustomSpeed by remember { mutableIntStateOf(ReaderSetting.mNovelAutoScrollCustomSpeed) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestStopTimed by rememberUpdatedState(stopTimed)
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) latestStopTimed()
                if (event == Lifecycle.Event.ON_RESUME) {
                    autoScrollSpeed = NovelAutoScrollSpeed.fromId(ReaderSetting.mNovelAutoScrollMode)
                    autoScrollCustomSpeed = ReaderSetting.mNovelAutoScrollCustomSpeed
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(paged, timedPageAllowed, loading, paragraphs.isEmpty(), paragraphSelectionActive, typography, dualColumn, dualHalfPage) {
        // 覆盖层、恢复与版式改变后必须重新由用户开启。
        stopTimed()
    }

    var viewportHeight by remember { mutableIntStateOf(0) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    // 翻页要滚动动画，而 detectTapGestures 的 onTap 不是挂起函数，所以借一个作用域
    val scope = rememberCoroutineScope()
    // 翻页距离：0 走整屏（留 10% 重叠，读起来有连续性），否则按「行 × 行高」
    val density = LocalDensity.current
    val baseStyle = LocalTextStyle.current
    val scrollMeasurer = rememberTextMeasurer()
    val scrollDistance =
        remember(viewportHeight, pageLines, typography.lineHeightSp, density) {
            if (pageLines <= 0) {
                viewportHeight * 0.9f
            } else {
                with(density) { (typography.lineHeightSp * pageLines).sp.toPx() }
            }
        }
    // 滚动模式选段期间以 0 禁止上层音量键翻页；关闭弹窗后恢复当前实际测量距离。
    val reportedScrollDistance =
        if (!paged && paragraphSelectionActive) 0f else scrollDistance
    LaunchedEffect(reportedScrollDistance) { onScrollDistanceChanged(reportedScrollDistance) }

    // 滚动模式的统一位置：章 + 段 + 原始段落字符偏移。
    // 行布局结果从实际渲染的 Text 回调收集，长段落也能按真实行顶换算字符位置。
    val sidePaddingPx = with(density) { typography.sidePadding.dp.toPx() }
    val scrollContentWidthPx = (viewportWidth - sidePaddingPx * 2f).toInt().coerceAtLeast(1)
    val scrollFontFamilyId = typography.fontFamily?.hashCode() ?: 0
    val scrollLayoutKey =
        remember(
            typography,
            viewportWidth,
            viewportHeight,
            density.density,
            density.fontScale,
            scrollContentWidthPx,
        ) {
            novelLayoutKey(
                columnWidthPx = scrollContentWidthPx,
                columnHeightPx = viewportHeight,
                columns = 1,
                fontSize = typography.fontSize,
                lineHeightPercent = typography.lineHeightPercent,
                paragraphSpacing = typography.paragraphSpacing,
                sidePadding = typography.sidePadding,
                firstLineIndent = typography.firstLineIndent,
                justify = typography.justify,
                fontFamilyId = scrollFontFamilyId,
                density = density.density,
                fontScale = density.fontScale,
            )
        }
    val indentPrefix = if (typography.firstLineIndent) "\u3000\u3000" else ""
    val indentLength = indentPrefix.length
    val mergedScrollStyle =
        remember(typography, baseStyle, palette.text) {
            baseStyle.merge(
                TextStyle(
                    fontFamily = typography.fontFamily,
                    fontSize = typography.fontSize.sp,
                    lineHeight = typography.lineHeightSp.sp,
                    color = palette.text,
                    textAlign = if (typography.justify) TextAlign.Justify else TextAlign.Start,
                ),
            )
        }
    val paragraphLayouts =
        remember(chapterIndex, scrollContentKey, scrollLayoutKey) {
            mutableMapOf<Int, NovelParagraphMetrics>()
        }

    fun metricsForParagraph(index: Int): NovelParagraphMetrics {
        val raw = paragraphs.getOrNull(index) ?: ""
        paragraphLayouts[index]?.let { return it }
        return NovelPaginator.measureParagraphMetrics(
            measurer = scrollMeasurer,
            displayText = indentPrefix + raw,
            style = mergedScrollStyle,
            maxWidthPx = scrollContentWidthPx,
            indentPrefixLength = indentLength,
            rawLength = raw.length,
        )
    }

    var scrollBinding by remember { mutableStateOf<NovelScrollBinding?>(null) }
    var scrollAnchor by remember { mutableStateOf<NovelLocation?>(null) }
    var scrollRestoring by remember { mutableStateOf(true) }
    val scrollSettleGate = remember { NovelSettleGate() }
    val latestOnPositionSettled by rememberUpdatedState(onPositionSettled)
    val latestOnRestoreConsumed by rememberUpdatedState(onRestoreConsumed)

    // 自动滚动默认停止；运行闸门、面板与续读标记只属于当前卷组合子树。
    val autoScrollRunGate = remember { NovelAutoScrollRunGate() }
    val autoScrollTouchGate = remember { NovelAutoScrollTouchGate() }
    var autoScrollPanelVisible by remember { mutableStateOf(false) }
    var autoScrollResumable by remember { mutableStateOf(false) }
    val latestOnAutoScrollRunningChange by rememberUpdatedState(onAutoScrollRunningChange)
    val latestOnAutoScrollInteraction by rememberUpdatedState(onAutoScrollInteraction)
    val latestAutoScrollSpeed by rememberUpdatedState(
        if (autoScrollSpeed == NovelAutoScrollSpeed.CUSTOM) autoScrollCustomSpeed.toFloat() else autoScrollSpeed.dpPerSecond,
    )
    val latestAutoScrollDensity by rememberUpdatedState(density.density)
    val autoScrollEligible =
        !paged &&
            !loading &&
            selectedParagraph == null &&
            paragraphs.isNotEmpty() &&
            restore == null &&
            !scrollRestoring

    // 停稳保存与自动滚动低频保存共用同一落位逻辑，保留逐页、恢复/重排与空正文保护，
    // 只在真正需要落盘时调用，避免复制两段大逻辑或每帧写入。
    fun persistSettledScrollPosition() {
        if (paged || scrollRestoring || paragraphs.isEmpty()) return
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return
        val itemIndex = first.index
        val pixelOffset = listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
        val location: NovelLocation
        val legacyItem: Int
        val legacyOffset: Int
        if (itemIndex <= 0) {
            location = NovelLocation(chapterIndex, 0, 0)
            legacyItem = 0
            legacyOffset = 0
        } else {
            val paragraphIndex = (itemIndex - 1).coerceIn(0, paragraphs.lastIndex)
            val raw = paragraphs[paragraphIndex]
            val metrics = paragraphLayouts[paragraphIndex] ?: metricsForParagraph(paragraphIndex)
            val charOffset =
                NovelLocationMapper.charOffsetAtY(
                    metrics = metrics,
                    yPx = pixelOffset.toFloat(),
                    rawLength = raw.length,
                )
            location = NovelLocation(chapterIndex, paragraphIndex, charOffset)
            legacyItem = itemIndex
            legacyOffset = pixelOffset
        }
        val sig =
            "$scrollLayoutKey|$scrollContentKey|$chapterIndex|${location.paragraphIndex}|" +
                "${location.charOffset}|$legacyItem|$legacyOffset"
        if (!scrollSettleGate.shouldEmit(sig)) return
        scrollBinding =
            NovelScrollBinding(
                chapterIndex = chapterIndex,
                layoutKey = scrollLayoutKey,
                contentKey = scrollContentKey,
                paragraphIndex = location.paragraphIndex,
                charOffset = location.charOffset,
            )
        scrollAnchor = location
        latestOnPositionSettled(
            NovelSettledPosition(
                location = location,
                pageIndex = 0,
                pageTotal = 0,
                legacyIndex = legacyItem,
                legacyOffset = legacyOffset,
            ),
        )
    }
    // 自动滚动协程跨重组存活，经最新状态引用调用，避免捕获旧章节或旧布局参数。
    val latestPersistSettledScrollPosition by rememberUpdatedState<() -> Unit>(
        { persistSettledScrollPosition() },
    )

    LaunchedEffect(autoScrollRunning) {
        if (autoScrollRunning) {
            // 自动滚动运行期间收起上下工具栏，避免遮挡正文
            toolbarVisible = false
        } else {
            autoScrollRunGate.stop()
            // 外部停止自动滚动时恢复工具栏，避免界面停留在无工具栏状态
            toolbarVisible = true
        }
    }

    // 选区激活或运行态被重新打开时停止自动滚动，避免长按后正文继续移动。
    LaunchedEffect(paragraphSelectionActive, autoScrollRunning) {
        if (paragraphSelectionActive && (autoScrollRunning || autoScrollRunGate.isRunning())) {
            autoScrollRunGate.stop()
            latestOnAutoScrollRunningChange(false)
            toolbarVisible = true
        }
    }

    // 切模式、恢复/重排、换章或正文变化都结束本轮自动滚动；需要继续时只能由用户再次显式开启。
    LaunchedEffect(
        paged,
        loading,
        chapterIndex,
        scrollContentKey,
        scrollLayoutKey,
        restore != null,
        paragraphs.isEmpty(),
    ) {
        autoScrollPanelVisible = false
        autoScrollResumable = false
        if (autoScrollRunning || autoScrollRunGate.isRunning()) {
            autoScrollRunGate.stop()
            latestOnAutoScrollRunningChange(false)
            // 切模式、换章或正文重排导致停止时恢复工具栏
            toolbarVisible = true
        }
    }

    LaunchedEffect(toolbarVisible) {
        if (!toolbarVisible) autoScrollPanelVisible = false
    }

    // 自动滚动只保留一个 listState.scroll 协程：同一滚动互斥域内逐帧等待并提交小步长，
    // 循环内只在既有节流点低频落位，不逐帧写状态或落盘；停止后由停稳流补最终落位。
    LaunchedEffect(autoScrollRunning, paged, listState) {
        if (!autoScrollRunning || paged) return@LaunchedEffect
        val run = autoScrollRunGate.activeRun() ?: return@LaunchedEffect
        try {
            listState.scroll {
                var previousFrameNanos = 0L
                val interactionGate = NovelAutoScrollInteractionGate()
                while (autoScrollRunGate.isActive(run) && !latestParagraphSelectionActive) {
                    val frameNanos = withFrameNanos { it }
                    if (!autoScrollRunGate.isActive(run) || latestParagraphSelectionActive) break
                    val frameDeltaNanos =
                        novelAutoScrollFrameDeltaNanos(previousFrameNanos, frameNanos)
                    previousFrameNanos = frameNanos
                    if (frameDeltaNanos <= 0L) continue
                    val stepPx =
                        novelAutoScrollStepPx(
                            frameDeltaNanos = frameDeltaNanos,
                            dpPerSecond = latestAutoScrollSpeed,
                            density = latestAutoScrollDensity,
                        )
                    if (stepPx <= 0f) continue
                    val consumedPx = scrollBy(stepPx)
                    if (shouldStopNovelAutoScrollAtEnd(consumedPx, listState.canScrollForward)) {
                        autoScrollRunGate.stop()
                        latestOnAutoScrollRunningChange(false)
                        // 章末停止自动滚动后恢复上下工具栏
                        toolbarVisible = true
                        break
                    }
                    if (shouldNotifyNovelAutoScrollInteraction(consumedPx, frameNanos, interactionGate)) {
                        latestOnAutoScrollInteraction()
                        // 持续滚动时 isScrollInProgress 保持 true，停稳流不会触发落盘；
                        // 复用停稳落位函数，在既有 15 秒有效移动节流点低频保存整段进度。
                        latestPersistSettledScrollPosition()
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            // 其他滚动操作抢占列表或生命周期取消时同步清运行态，避免按钮仍显示为暂停。
            if (autoScrollRunGate.isActive(run)) {
                autoScrollRunGate.stop()
                latestOnAutoScrollRunningChange(false)
                // 自动滚动被取消后恢复工具栏
                toolbarVisible = true
            }
            throw cancelled
        }
    }

    // 滚动模式定位/恢复/重排：统一在同一个 effect 里完成，先定位、等一帧、再消费恢复并上报，
    // 避免首帧把位置写成 0，也避免恢复 pending 被提前清掉后旧位置又被覆盖。
    LaunchedEffect(
        paged,
        chapterIndex,
        scrollContentKey,
        scrollLayoutKey,
        restore,
        viewportWidth,
        paragraphs.isEmpty(),
    ) {
        if (paged) return@LaunchedEffect
        if (paragraphs.isEmpty() || viewportWidth <= 0) return@LaunchedEffect
        val pending = restore?.takeIf { it.chapterIndex == chapterIndex }
        val currentBinding = scrollBinding
        val bindingMatches =
            currentBinding != null &&
                currentBinding.chapterIndex == chapterIndex &&
                currentBinding.layoutKey == scrollLayoutKey &&
                currentBinding.contentKey == scrollContentKey
        if (pending == null && bindingMatches) return@LaunchedEffect
        scrollRestoring = true
        val sameChapterReflow =
            currentBinding != null &&
                currentBinding.chapterIndex == chapterIndex &&
                (
                    currentBinding.layoutKey != scrollLayoutKey ||
                        currentBinding.contentKey != scrollContentKey
                )
        val target =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore = pending,
                chapterIndex = chapterIndex,
                anchorLocation = scrollAnchor,
                sameChapterReflow = sameChapterReflow,
                metricsOf = { index -> metricsForParagraph(index) },
            )
        val atEnd = pending?.atEnd == true
        listState.scrollToItem(target.itemIndex, target.offsetPx)
        if (atEnd) {
            // 章尾恢复对齐到列表底部，单段超长时也能真正到达章尾
            val layout = listState.layoutInfo
            val lastItem = layout.visibleItemsInfo.lastOrNull { it.index == paragraphs.size }
            if (lastItem != null) {
                val delta = lastItem.offset + lastItem.size + layout.afterContentPadding - layout.viewportEndOffset
                if (delta > 0) listState.scroll { scrollBy((delta + 1).toFloat()) }
            }
        }
        // 等一帧，让 LazyColumn 真正应用新的滚动位置后再放开落盘
        withFrameNanos { }
        val pendingLocation = pending?.location?.takeIf { it.chapterIndex == chapterIndex }
        val settledLocation =
            if (atEnd) {
                NovelLocation(chapterIndex, paragraphs.lastIndex, paragraphs.last().length)
            } else {
                target.location
            }
        val anchor = if (atEnd) settledLocation else pendingLocation ?: settledLocation
        scrollBinding =
            NovelScrollBinding(
                chapterIndex = chapterIndex,
                layoutKey = scrollLayoutKey,
                contentKey = scrollContentKey,
                paragraphIndex = settledLocation.paragraphIndex,
                charOffset = settledLocation.charOffset,
            )
        scrollAnchor = anchor
        val sig =
            "$scrollLayoutKey|$scrollContentKey|$chapterIndex|${settledLocation.paragraphIndex}|" +
                "${settledLocation.charOffset}|${target.itemIndex}|${target.offsetPx}"
        scrollSettleGate.reset()
        if (pending != null) latestOnRestoreConsumed()
        scrollRestoring = false
        if (scrollSettleGate.shouldEmit(sig)) {
            latestOnPositionSettled(
                NovelSettledPosition(
                    location = settledLocation,
                    pageIndex = 0,
                    pageTotal = 0,
                    legacyIndex = target.itemIndex,
                    legacyOffset = target.offsetPx,
                ),
            )
        }
    }

    // 用户滚动停下后把统一位置交给上层落盘；恢复/重排期间抑制中间状态。
    LaunchedEffect(listState, paged, chapterIndex, scrollContentKey, scrollLayoutKey, paragraphs) {
        if (paged) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) latestPersistSettledScrollPosition()
        }
    }

    // 已读百分比。
    //
    // LazyColumn 第 0 项是章节标题，不能算正文，正文条目下标为 1..paragraphs.size。
    // 百分比由同文件纯函数按「最后可见正文」折算：长段落用视口底部相对段首的比例计算，
    // 只有末尾完整到达且 !canScrollForward 时才给 100%，仍可继续滚动时最多 99%。
    // remember 同时以 listState 和 paragraphs 为键，避免切章或列表状态替换后复用旧闭包；
    // derivedStateOf 只在结果变化时通知，配合调用处延迟读取，避免滚动逐帧重组整个界面。
    val percent by remember(listState, paragraphs) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            novelScrollReadPercent(
                bodyCount = paragraphs.size,
                viewportEndOffset = layoutInfo.viewportEndOffset,
                canScrollForward = listState.canScrollForward,
                visibleItems = layoutInfo.visibleItemsInfo,
                index = { it.index },
                offset = { it.offset },
                size = { it.size },
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        // 背景放在滚动容器外层，翻页时保持固定。
        if (palette.imageUri.isNotEmpty()) {
            NovelBackgroundImage(
                uri = palette.imageUri,
                dim = palette.imageDim,
                edit = NovelBackgroundEdits.get(palette.imageUri),
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 逐页模式：正文交给 HorizontalPager；滚动模式仍是下面这个 LazyColumn。
        // 两条路径共用背景、工具栏与设置页，只换正文容器。
        if (!loading && paragraphs.isEmpty()) {
            Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(uiString(R.string.book_novel_load_failed), color = palette.text)
                Row {
                    TextButton(onClick = onBack) { Text(uiString(UiR.string.base_action_back), color = palette.text) }
                    TextButton(onClick = onRetry) { Text(uiString(R.string.book_reader_retry), color = palette.text) }
                }
            }
        } else if (paged) {
            NovelPagedContent(
                paragraphs = paragraphs,
                chapterIndex = chapterIndex,
                chapterCount = chapterCount,
                loading = loading,
                typography = typography,
                palette = palette,
                initialPage = initialPage,
                tapToPage = tapToPage,
                tapZones = tapZones,
                hasPrevVolume = hasPrevVolume,
                hasNextVolume = hasNextVolume,
                dualColumn = dualColumn,
                dualHalfPage = dualHalfPage,
                restore = restore,
                onRestoreConsumed = onRestoreConsumed,
                paragraphsFor = paragraphsFor,
                displayState = pagedDisplayState,
                onPositionSettled = onPositionSettled,
                onRegisterKeyHandler = { handler ->
                    onRegisterKeyHandler { direction ->
                        latestStopTimed()
                        handler(direction)
                    }
                },
                onPrevChapter = onPrevChapter,
                onNextChapter = onNextChapter,
                onToggleToolbar = { toolbarVisible = !toolbarVisible },
                modifier = Modifier.fillMaxSize(),
                onParagraphSelected = onParagraphSelect,
                paragraphSelectionActive = paragraphSelectionActive,
                onLayoutChanged = {
                    if (timedRunning) {
                        stopTimed()
                        toolbarVisible = true
                    }
                },
                timedRunning = timedRunning,
                timedSeconds = ReaderSetting.mNovelTimedSeconds,
                onStopTimed = {
                    stopTimed()
                    toolbarVisible = true
                },
                isTimedActive = {
                    timedRunning && timedPageAllowed &&
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                },
                onTimedInteraction = onAutoScrollInteraction,
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding =
                    PaddingValues(
                        start = typography.sidePadding.dp,
                        end = typography.sidePadding.dp,
                        top = dimensionResource(baseR.dimen.base_dp10),
                        // 底部给工具栏留出高度，否则最后一段会被挡住
                        bottom = dimensionResource(baseR.dimen.base_dp96),
                    ),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged {
                            viewportHeight = it.height
                            viewportWidth = it.width
                            onViewportHeightChanged(it.height)
                        }
                        // 自动滚动中正文落指先停本轮并记下吞点击标记，不消费拖动事件；
                        // 随后的点击分区读取该标记，避免停止手势被误当成翻页或工具栏切换。
                        .pointerInput(autoScrollTouchGate, autoScrollRunGate) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val wasAutoScrolling = autoScrollRunGate.isRunning()
                                autoScrollTouchGate.onBodyTouch(wasAutoScrolling)
                                if (wasAutoScrolling) {
                                    autoScrollRunGate.stop()
                                    latestOnAutoScrollRunningChange(false)
                                    // 触碰正文停止自动滚动并恢复工具栏，本次点击由吞点击标记拦截
                                    toolbarVisible = true
                                }
                            }
                        }
                        // 点击分区。LazyColumn 只消费拖动、不消费点击，所以这个外层手势能拿到单击事件。
                        // scrollDistance 必须进 key：pointerInput 的块只在 key 变化时重建，
                        // 漏了它的话，改完翻页距离后点击仍在用旧的捕获值。
                        .pointerInput(tapToPage, tapZones, scrollDistance) {
                            detectTapGestures { offset ->
                                // 直接读取选区状态，确保同一手势内刚建立的选区在释放时也能拦住翻页。
                                if (selectedParagraphState.value != null) {
                                    return@detectTapGestures
                                }
                                if (autoScrollTouchGate.consumeSuppressedTap()) {
                                    return@detectTapGestures
                                }
                                val direction = tapZones.direction(offset.x, offset.y, size.width, size.height)
                                if (!tapToPage || direction == 0) {
                                    toolbarVisible = !toolbarVisible
                                } else {
                                    scope.launch { listState.animateScrollBy(direction * scrollDistance) }
                                }
                            }
                        },
            ) {
                item(key = "title") {
                    Text(
                        text = chapterTitle,
                        style =
                            TextStyle(
                                fontFamily = typography.fontFamily,
                                fontSize = (typography.fontSize + 3).sp,
                                // 自定义字体往往只装了常规字重；这里强制 Bold 会让 Compose
                                // 回退到系统字体，看起来像"换了字体没反应"。有自定义字体时用常规字重。
                                fontWeight = if (typography.fontFamily == null) FontWeight.Bold else FontWeight.Normal,
                                color = palette.text,
                            ),
                        modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp12)),
                    )
                }
                itemsIndexed(paragraphs) { index, paragraph ->
                    val selectionModifier =
                        if (paragraph.isNotBlank()) {
                            Modifier.novelParagraphSelection(
                                text = paragraph,
                                onSelect = { onParagraphSelect(NovelParagraphTarget(chapterIndex, index, paragraph)) },
                            )
                        } else {
                            Modifier
                        }
                    Text(
                        text = if (typography.firstLineIndent) "\u3000\u3000$paragraph" else paragraph,
                        style = mergedScrollStyle,
                        modifier =
                            Modifier
                                .padding(bottom = typography.paragraphSpacing.dp)
                                .then(selectionModifier),
                        onTextLayout = { layout ->
                            paragraphLayouts[index] =
                                NovelPaginator.metricsFromLayout(
                                    layout = layout,
                                    indentPrefixLength = indentLength,
                                    rawLength = paragraph.length,
                                )
                        },
                    )
                }
            }
        }

        if (loading) {
            Text(
                text = uiString(UiR.string.base_ui_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.text.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // ===== 顶部工具栏 =====
        if (paragraphs.isNotEmpty()) {
            ReaderControlsAccessibility { toolbarVisible = !toolbarVisible }
        }

        if (toolbarVisible && paragraphs.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(
                                start = dimensionResource(baseR.dimen.base_dp5),
                                end = dimensionResource(baseR.dimen.base_dp10),
                                top = dimensionResource(baseR.dimen.base_dp2_5),
                                bottom = dimensionResource(baseR.dimen.base_dp2_5),
                            ),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                NovelTopBarTitle(
                                    chapterTitle = chapterTitle,
                                    paged = paged,
                                    pagedDisplay = pagedDisplayState,
                                    chapterTitleFor = chapterTitleFor,
                                )
                            }
                            NovelDeviceInfo()
                        }
                        // 「已读」单独占一格且不允许省略：书名很长时被截掉的应该是书名，
                        // 而不是进度——进度是这行里唯一随时在变的信息。
                        // 三段用颜色与间距区分，不用「·」之类的分隔符：
                        // 书名（次要色，可省略）/ 章节位置（主色）/ 已读（正文色）。
                        // 只有书名参与收缩，后两段永远完整。
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = bookName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                // fill = true：把右侧两段推到最右边，而不是紧跟在书名后面
                                modifier = Modifier.weight(1f),
                            )
                            if (NovelInfoOptions.enabled(NovelInfoOptions.CHAPTER)) {
                                NovelTopBarChapter(
                                    chapterIndex = chapterIndex,
                                    chapterCount = chapterCount,
                                    paged = paged,
                                    pagedDisplay = pagedDisplayState,
                                )
                            }
                            if (NovelInfoOptions.enabled(NovelInfoOptions.PROGRESS)) {
                                NovelTopBarPage(
                                    paged = paged,
                                    pagedDisplay = pagedDisplayState,
                                    percent = { percent },
                                )
                            }
                        }
                    }
                }
            }
        }

        // ===== 底部工具栏：上一章 / 下一章 + 目录 / 夜间 / 设置 =====
        if (toolbarVisible && paragraphs.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape =
                    RoundedCornerShape(
                        topStart = dimensionResource(baseR.dimen.base_dp10),
                        topEnd = dimensionResource(baseR.dimen.base_dp10),
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .verticalScroll(rememberScrollState()),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                    ) {
                        // 首章且存在上一卷时切卷，末章且存在下一卷时切卷；卷边界禁用，卷内保持章节行为。
                        TextButton(onClick = onPrevChapterButton, enabled = chapterIndex > 0 || hasPrevVolume) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                            )
                            Text(
                                text =
                                    if (chapterIndex == 0 && hasPrevVolume) {
                                        androidx.compose.ui.res
                                            .stringResource(com.crow.module_book.R.string.book_previous_volume)
                                    } else {
                                        androidx.compose.ui.res
                                            .stringResource(com.crow.base.R.string.base_action_previous_chapter)
                                    },
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (returnOriginalAvailable) {
                            // 放在上一章/下一章之间并带权重，窄屏与英文大字下由单行省略收缩，不挤占顶栏页码
                            TextButton(
                                onClick = onReturnOriginal,
                                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp5)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = uiString(R.string.book_return_original_position),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        TextButton(
                            onClick = onNextChapterButton,
                            enabled = chapterIndex < chapterCount - 1 || hasNextVolume,
                        ) {
                            Text(
                                text =
                                    if (chapterIndex == chapterCount - 1 && hasNextVolume) {
                                        androidx.compose.ui.res
                                            .stringResource(com.crow.module_book.R.string.book_next_volume)
                                    } else {
                                        androidx.compose.ui.res
                                            .stringResource(com.crow.base.R.string.base_action_next_chapter)
                                    },
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        }
                    }
                    if (!paged && autoScrollPanelVisible) {
                        NovelAutoScrollPanel(
                            speed = autoScrollSpeed,
                            customSpeed = autoScrollCustomSpeed,
                            resumable = autoScrollResumable,
                            startEnabled = autoScrollEligible,
                            onSpeedChange = {
                                ReaderSetting.saveNovelAutoScrollMode(it.id)
                                autoScrollSpeed = it
                            },
                            onCustomSpeedChange = {
                                ReaderSetting.saveNovelAutoScrollCustomSpeed(it)
                                ReaderSetting.saveNovelAutoScrollMode(NovelAutoScrollSpeed.CUSTOM.id)
                                autoScrollCustomSpeed = it
                                autoScrollSpeed = NovelAutoScrollSpeed.CUSTOM
                            },
                            onStart = {
                                if (autoScrollEligible) {
                                    autoScrollPanelVisible = false
                                    autoScrollResumable = true
                                    // 开始自动滚动时收起上下工具栏，让正文不被遮挡
                                    toolbarVisible = false
                                    autoScrollRunGate.start()
                                    latestOnAutoScrollRunningChange(true)
                                }
                            },
                        )
                    }
                    NovelSeekBar(
                        paged = paged,
                        chapterIndex = chapterIndex,
                        chapterTitle = chapterTitle,
                        chapterCount = chapterCount,
                        paragraphCount = paragraphs.size,
                        pagedDisplayState = pagedDisplayState,
                        chapterTitleFor = chapterTitleFor,
                        listState = listState,
                        enabled = !loading,
                        onSeek = onSeek,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
                    ) {
                        ReaderBarAction(
                            icon = { tint -> Icon(Icons.Filled.Menu, null, tint = tint) },
                            label = uiString(UiR.string.base_action_contents),
                            onClick = onOpenChapters,
                            modifier = Modifier.weight(1f),
                        )
                        ReaderBarAction(
                            icon = { tint -> NovelBookmarkGlyph(tint = tint) },
                            label = uiString(R.string.book_bookmarks_title),
                            onClick = onOpenBookmarks,
                            modifier = Modifier.weight(1f),
                        )
                        if (paged) {
                            ReaderBarAction(
                                icon = { tint -> Icon(Icons.Filled.PlayArrow, null, tint = tint) },
                                label = uiString(R.string.book_novel_timed_action),
                                onClick = { timedDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (!paged) {
                            ReaderBarAction(
                                icon = { tint ->
                                    Icon(
                                        imageVector =
                                            if (autoScrollRunning) {
                                                Icons.Filled.Pause
                                            } else {
                                                Icons.Filled.PlayArrow
                                            },
                                        // 下方已有可见文字标签，图标对读屏标为装饰，避免重复朗读
                                        contentDescription = null,
                                        tint = tint,
                                        // 固定图标尺寸，保持与其他栏按钮一致的触控宽度
                                        modifier = Modifier.size(24.dp),
                                    )
                                },
                                label =
                                    if (autoScrollRunning) {
                                        uiString(R.string.book_novel_auto_scroll_pause)
                                    } else {
                                        uiString(R.string.book_novel_auto_scroll_action)
                                    },
                                onClick = {
                                    if (autoScrollRunning) {
                                        autoScrollRunGate.stop()
                                        latestOnAutoScrollRunningChange(false)
                                        toolbarVisible = true
                                    } else {
                                        autoScrollPanelVisible = !autoScrollPanelVisible
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ReaderBarAction(
                            icon = { tint ->
                                Icon(
                                    imageVector = if (isNight) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = null,
                                    tint = tint,
                                )
                            },
                            label = if (isNight) uiString(UiR.string.base_ui_day) else uiString(UiR.string.base_ui_night),
                            onClick = onToggleNight,
                            modifier = Modifier.weight(1f),
                        )
                        ReaderBarAction(
                            icon = { tint -> Icon(Icons.Filled.Settings, null, tint = tint) },
                            label = uiString(UiR.string.base_action_settings),
                            onClick = onOpenSettings,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (timedDialog) {
            val entry = pagedDisplayState.entry
            val canStart =
                timedPageAllowed && !loading && restore == null && !paragraphSelectionActive &&
                    entry != null && (entry.pageIndex < entry.pageCount - 1 || entry.chapterIndex < chapterCount - 1) &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            NovelNumberInputDialog(
                title = uiString(R.string.book_novel_timed_action),
                label = uiString(R.string.book_novel_timed_interval) + " (" + uiString(R.string.book_novel_seconds) + ")",
                initialValue = ReaderSetting.mNovelTimedSeconds,
                range = ReaderSetting.NOVEL_TIMED_MIN..ReaderSetting.NOVEL_TIMED_MAX,
                confirmLabel = uiString(R.string.book_novel_timed_start),
                confirmEnabled = canStart,
                hint = uiString(R.string.book_novel_timed_touch_hint),
                unavailableMessage = if (canStart) null else uiString(R.string.book_novel_timed_unavailable),
                onDismiss = { timedDialog = false },
                onConfirm = { seconds ->
                    ReaderSetting.saveNovelTimedSeconds(seconds)
                    timedDialog = false
                    if (canStart && paged && paragraphs.isNotEmpty() &&
                        !paragraphSelectionActive &&
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        toolbarVisible = false
                        timedRunning = true
                    }
                },
            )
        }

        selectedParagraph?.let { target ->
            NovelParagraphSelectionDialog(
                target = target,
                onDismiss = onDismissParagraphSelection,
                onBookmark = { location, selected ->
                    onSelectedBookmark(location, selected)
                    onDismissParagraphSelection()
                },
            )
        }
    }
}

/** 预设与自定义共用同一运行入口，取消输入时保留当前选择。 */
@Composable
private fun NovelAutoScrollPanel(
    speed: NovelAutoScrollSpeed,
    customSpeed: Int,
    resumable: Boolean,
    startEnabled: Boolean,
    onSpeedChange: (NovelAutoScrollSpeed) -> Unit,
    onCustomSpeedChange: (Int) -> Unit,
    onStart: () -> Unit,
) {
    var customDialog by remember { mutableStateOf(false) }
    val startLabel =
        uiString(
            if (resumable) R.string.book_novel_auto_scroll_resume else R.string.book_novel_auto_scroll_start,
        )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                    vertical = dimensionResource(baseR.dimen.base_dp2_5),
                ),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
        ) {
            val wide = maxWidth >= (480 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
            val presets: @Composable (Modifier) -> Unit = { itemModifier ->
                for (option in listOf(NovelAutoScrollSpeed.SLOW, NovelAutoScrollSpeed.NORMAL, NovelAutoScrollSpeed.FAST)) {
                    NovelSpeedOption(
                        label =
                            uiString(
                                when (option) {
                                    NovelAutoScrollSpeed.SLOW -> R.string.book_novel_auto_scroll_speed_slow
                                    NovelAutoScrollSpeed.NORMAL -> R.string.book_novel_auto_scroll_speed_normal
                                    NovelAutoScrollSpeed.FAST -> R.string.book_novel_auto_scroll_speed_fast
                                    NovelAutoScrollSpeed.CUSTOM -> R.string.book_novel_speed_custom
                                },
                            ),
                        selected = speed == option,
                        onClick = { onSpeedChange(option) },
                        modifier = itemModifier,
                    )
                }
            }
            val actions: @Composable (Modifier) -> Unit = { itemModifier ->
                NovelSpeedOption(
                    label = uiString(R.string.book_novel_speed_value, customSpeed),
                    selected = speed == NovelAutoScrollSpeed.CUSTOM,
                    onClick = { customDialog = true },
                    modifier = itemModifier,
                )
                TextButton(
                    onClick = onStart,
                    enabled = startEnabled,
                    modifier = itemModifier.heightIn(min = 48.dp),
                ) {
                    Text(startLabel, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    presets(Modifier.weight(1f))
                    actions(Modifier.weight(1f))
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        presets(Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        actions(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (customDialog) {
        NovelNumberInputDialog(
            title = uiString(R.string.book_novel_speed_custom),
            label = uiString(R.string.book_novel_speed_label) + " (" + uiString(R.string.book_novel_speed_unit) + ")",
            initialValue = customSpeed,
            range = NOVEL_AUTO_SCROLL_SPEED_MIN..NOVEL_AUTO_SCROLL_SPEED_MAX,
            resetValue = NOVEL_AUTO_SCROLL_SPEED_DEFAULT,
            confirmLabel = uiString(UiR.string.base_action_confirm),
            onDismiss = { customDialog = false },
            onConfirm = {
                onCustomSpeedChange(it)
                customDialog = false
            },
        )
    }
}

/** 预设与自定义使用一致的选中语义和触控高度。 */
@Composable
private fun NovelSpeedOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected },
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
    }
}

/** 顶栏标题：逐页滑动中按最近页所在章节向 Activity 查询标题，仅此小区域随显示状态重组。 */
@Composable
private fun NovelTopBarTitle(
    chapterTitle: String,
    paged: Boolean,
    pagedDisplay: NovelPagedDisplayState,
    chapterTitleFor: (Int) -> String,
) {
    val title =
        if (paged) {
            val entry = pagedDisplay.entry
            if (entry != null) chapterTitleFor(entry.chapterIndex) else chapterTitle
        } else {
            chapterTitle
        }
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 顶栏章节号：逐页滑动中跟随最近页的章节下标，滚动模式仍显示当前章。 */
@Composable
private fun NovelTopBarChapter(
    chapterIndex: Int,
    chapterCount: Int,
    paged: Boolean,
    pagedDisplay: NovelPagedDisplayState,
) {
    if (chapterCount <= 0) return
    val displayChapter =
        if (paged) pagedDisplay.entry?.chapterIndex ?: chapterIndex else chapterIndex
    Text(
        text = uiString(UiR.string.base_ui_reading_chapter, displayChapter + 1, chapterCount),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
    )
}

/** 顶栏页码：与底部胶囊共用显示状态，逐页模式显示最近页的章内页号与总页数。 */
@Composable
private fun NovelTopBarPage(
    paged: Boolean,
    pagedDisplay: NovelPagedDisplayState,
    percent: () -> Int,
) {
    val entry = if (paged) pagedDisplay.entry else null
    Text(
        text =
            if (entry != null) {
                uiString(UiR.string.base_ui_reading_page, entry.pageIndex + 1, entry.pageCount)
            } else {
                uiString(UiR.string.base_ui_percentage, percent())
            },
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        softWrap = false,
    )
}

/** 底部工具栏的一个动作：图标在上、文字在下，入口按权重等宽排布以适配窄屏与大字号。 */
@Composable
private fun ReaderBarAction(
    icon: @Composable (Color) -> Unit,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = dimensionResource(baseR.dimen.base_dp2_5)),
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            icon(MaterialTheme.colorScheme.onSurface)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 按给定像素距离翻页；[direction] 为 -1 上翻、1 下翻。 */
suspend fun scrollByDistance(
    state: LazyListState,
    distance: Float,
    direction: Int,
) {
    if (distance <= 0f) return
    state.animateScrollBy(direction * distance)
}

/**
 * 计算滚动模式的阅读百分比。
 *
 * 第 0 项是标题，正文条目为 1..[bodyCount]。未布局（视口未测量或没有可见条目）、
 * 空正文、只露出标题时返回 0；只有末尾正文完整可见且 [canScrollForward] 为 false 时
 * 才返回 100；其余情况最多 99。长段落按最后可见正文从段首到视口底部的可见比例折算，
 * 全程使用 Long/Double，避免章节很大时下标乘 100 发生 Int 溢出。
 *
 * 通过 [index]/[offset]/[size] 取值 lambda 直接读取原始可见条目，调用方无需先 map
 * 成中间集合；内联后用下标 while 单遍扫描，不创建迭代器、中间集合或快照。
 * 同一正文下标只取首个可见项，乱序或尾部混入标题项都不影响结果。
 */
internal inline fun <T> novelScrollReadPercent(
    bodyCount: Int,
    viewportEndOffset: Int,
    canScrollForward: Boolean,
    visibleItems: List<T>,
    index: (T) -> Int,
    offset: (T) -> Int,
    size: (T) -> Int,
): Int {
    if (bodyCount <= 0 || viewportEndOffset <= 0 || visibleItems.isEmpty()) return 0
    var selectedPosition = -1
    var lastBodyIndex = 0
    var position = 0
    val itemCount = visibleItems.size
    while (position < itemCount) {
        val itemIndex = index(visibleItems[position])
        // 仅接受有效正文下标；严格大于才更新，保证同下标保留首个可见项。
        if (itemIndex >= 1 && itemIndex <= bodyCount && itemIndex > lastBodyIndex) {
            lastBodyIndex = itemIndex
            selectedPosition = position
        }
        position++
    }
    if (selectedPosition < 0) return 0
    val lastBody = visibleItems[selectedPosition]
    val lastBodySize = size(lastBody)
    if (lastBodySize <= 0) return 0
    val itemStart = offset(lastBody).toLong()
    val itemEnd = itemStart + lastBodySize.toLong()
    val viewportEnd = viewportEndOffset.toLong()
    val visiblePx =
        (minOf(itemEnd, viewportEnd) - itemStart)
            .coerceIn(0L, lastBodySize.toLong())
    val fraction = visiblePx.toDouble() / lastBodySize.toDouble()
    val endFullyReached = lastBodyIndex == bodyCount && itemEnd <= viewportEnd
    if (!canScrollForward && endFullyReached) return 100
    val completed = lastBodyIndex - 1
    val raw = (completed.toDouble() + fraction) * 100.0 / bodyCount.toDouble()
    return raw.toInt().coerceIn(0, 99)
}
