package com.crow.module_book.reader.novel

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 逐页阅读实时显示状态：顶栏与底部胶囊共享同一份窗口映射结果，只在翻到最近页时更新。 */
@Stable
internal class NovelPagedDisplayState {
    var entry: NovelWindowEntry? by mutableStateOf<NovelWindowEntry?>(null)
}

/** Pager 观察值：窗口按引用比较，避免每帧对整窗页面列表做深度相等判断。 */
private class NovelPagerObservation(
    val raw: Int,
    val scrolling: Boolean,
    val target: NovelPageKey?,
    val window: NovelPagingWindow,
    val desiredRaw: Int,
    val preferTarget: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NovelPagerObservation) return false
        return raw == other.raw &&
            scrolling == other.scrolling &&
            target == other.target &&
            window === other.window &&
            desiredRaw == other.desiredRaw &&
            preferTarget == other.preferTarget
    }

    override fun hashCode(): Int {
        var result = raw
        result = 31 * result + scrolling.hashCode()
        result = 31 * result + (target?.hashCode() ?: 0)
        result = 31 * result + System.identityHashCode(window)
        result = 31 * result + desiredRaw
        result = 31 * result + preferTarget.hashCode()
        return result
    }
}

/** 后台预分页触发条件：窗口中心、三章内容键与正文可用性任一变化时重新检查。 */
private data class NovelPrefetchTrigger(
    val centerChapter: Int,
    val centerKey: String,
    val prevKey: String,
    val nextKey: String,
    val centerReady: Boolean,
    val prevReady: Boolean,
    val nextReady: Boolean,
)

/** 列表引用键：避免窗口重组的 remember 对整章页面列表做深度相等比较。 */
private class NovelPageListRef(
    val pages: List<NovelPage>,
) {
    override fun equals(other: Any?): Boolean = other is NovelPageListRef && pages === other.pages

    override fun hashCode(): Int = System.identityHashCode(pages)
}

/**
 * 逐页模式的正文区。
 *
 * 排版与切分交给 [NovelPaginator]，本组件负责把某一页的栏摆出来、裁掉溢出并处理手势：
 * 按自定义分区翻页或打开工具栏，音量键与点击复用同一套跨章逻辑。
 *
 * 五个关键点：
 * 1. **可用区域从渲染正文的那个 Column 上量**，不要用外层尺寸再自己扣状态栏/内边距。
 * 2. **一栏摆的是完整段落，不是切开的片段**，靠裁剪露出该栏的部分。段落只排版一次，
 *    行距与段间距不会因为切片而重复计算，栏底既不会空一大块，也不会切到半个字。
 * 3. **栏宽先定下来再测量**：分两栏时正文宽度是「(可用宽 − 栏间距) / 2」，
 *    测量和渲染必须用同一个宽度，否则换行位置不同，高度全错。
 * 4. **真实连续相邻章翻页**：窗口是「上一章全部页 + 当前章全部页 + 下一章全部页」，
 *    相邻章不再按固定页数截断，直接复用已分页列表引用与 O(1) 下标映射。连续滑动跨入
 *    相邻章时，在停稳前按可见章滚动这个有界三章窗口，Pager 依靠稳定 Long key 保持当前页
 *    与拖动偏移，不强制滚动或回中。
 * 5. **相邻章在后台预分页**：窗口中心章与前后相邻章都由 Activity 的章节正文回调按需取
 *    已有列表引用，后台任务各自创建独立的 [TextMeasurer]，不共享主线程测量器或 Compose
 *    缓存；结果回到主线程后才写入有界 LRU 缓存。版式/正文变化会让旧任务取消、旧缓存失效。
 */
@Composable
internal fun NovelPagedContent(
    paragraphs: List<String>,
    chapterIndex: Int,
    chapterCount: Int,
    loading: Boolean,
    typography: NovelTypography,
    palette: NovelPalette,
    /** 是否允许分两栏；真正分不分还要看屏幕尺寸 */
    dualColumn: Boolean,
    dualHalfPage: Boolean,
    tapToPage: Boolean,
    tapZones: NovelTapZones,
    hasPrevVolume: Boolean,
    hasNextVolume: Boolean,
    /** 兼容旧调用的初始页号；统一位置存在时优先使用 restore */
    initialPage: Int,
    restore: NovelRestore? = null,
    onRestoreConsumed: () -> Unit = {},
    onPositionSettled: (NovelSettledPosition) -> Unit,
    onRegisterKeyHandler: ((Int) -> Unit) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToggleToolbar: () -> Unit,
    /** 按章节下标取正文列表引用：用于后台预分页与跨章滚动窗口，越界返回空列表 */
    paragraphsFor: (Int) -> List<String> = { index ->
        if (index == chapterIndex) paragraphs else emptyList()
    },
    /** 顶栏与底部胶囊共享的实时显示状态 */
    displayState: NovelPagedDisplayState = remember { NovelPagedDisplayState() },
    modifier: Modifier = Modifier,
    /** 段落选中回调：由顶层持有选区弹窗状态 */
    onParagraphSelected: (NovelParagraphTarget) -> Unit = {},
    /** 段落选区是否激活：激活期间停止点击与音量键翻页 */
    paragraphSelectionActive: Boolean = false,
    onLayoutChanged: () -> Unit = {},
    timedRunning: Boolean = false,
    timedSeconds: Int = ReaderSetting.NOVEL_TIMED_DEFAULT,
    onStopTimed: () -> Unit = {},
    isTimedActive: () -> Boolean = { false },
    onTimedInteraction: () -> Unit = {},
) {
    val density = LocalDensity.current
    val fontResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current

    // 必须和 Text 实际使用的样式完全一致。
    //
    // Text 会把传入的 style 合并到 LocalTextStyle 上，主题里的字间距、字体特性
    // 等属性会跟着进来；只拿自己构造的样式去测量，测出来的行数和渲染出来的行数
    // 会有细微差别，累积到栏底就是最后一行被切掉一半。
    val baseStyle = LocalTextStyle.current
    val textStyle =
        remember(typography, baseStyle) {
            baseStyle.merge(
                TextStyle(
                    fontFamily = typography.fontFamily,
                    fontSize = typography.fontSize.sp,
                    lineHeight = typography.lineHeightSp.sp,
                    textAlign = if (typography.justify) TextAlign.Justify else TextAlign.Start,
                ),
            )
        }
    val paragraphSpacingPx = with(density) { typography.paragraphSpacing.dp.toPx() }
    val gutterPx = with(density) { COLUMN_GUTTER.toPx() }

    // 正文可用区（已扣掉两侧留白与系统栏）：由渲染正文的那个 Column 量出来
    var areaWidth by remember { mutableIntStateOf(0) }
    var areaHeight by remember { mutableIntStateOf(0) }

    val areaWidthDp = with(density) { areaWidth.toDp().value }
    val areaHeightDp = with(density) { areaHeight.toDp().value }
    val columns =
        novelColumnCount(
            dualColumn = dualColumn,
            widthDp = areaWidthDp,
            heightDp = areaHeightDp,
            fontSize = typography.fontSize,
        )
    val columnWidthPx =
        if (columns == 2) {
            ((areaWidth - gutterPx) / 2f).toInt()
        } else {
            areaWidth
        }
    // 比渲染宽度窄 1~2px：让测量结果只会「偏高」不会「偏矮」。
    // 偏高的代价是栏底偶尔空一行，偏矮的代价是最后一行被切掉——后者不能接受。
    val measureWidthPx = (columnWidthPx - 2).coerceAtLeast(1)

    val fontFamilyId = typography.fontFamily?.hashCode() ?: 0
    val geometryKey =
        remember(
            columnWidthPx,
            areaHeight,
            columns,
            dualHalfPage,
            typography,
            fontFamilyId,
            density.density,
            density.fontScale,
        ) {
            novelLayoutKey(
                columnWidthPx = columnWidthPx,
                columnHeightPx = areaHeight,
                columns = columns,
                fontSize = typography.fontSize,
                lineHeightPercent = typography.lineHeightPercent,
                paragraphSpacing = typography.paragraphSpacing,
                sidePadding = typography.sidePadding,
                firstLineIndent = typography.firstLineIndent,
                justify = typography.justify,
                fontFamilyId = fontFamilyId,
                density = density.density,
                fontScale = density.fontScale,
            )
        }
    val layoutKey = if (columns == 2 && dualHalfPage) "$geometryKey|half" else geometryKey
    val latestOnLayoutChanged by rememberUpdatedState(onLayoutChanged)
    LaunchedEffect(layoutKey) { latestOnLayoutChanged() }
    // 分页结果按「章 + 正文内容 + 版式」缓存。只在主线程读写；后台任务只返回不可变结果。
    val pageCache = remember { NovelPageCache(PAGE_CACHE_LIMIT) }
    val diagnostics = remember { if (NovelPaginationMonitor.enabled()) NovelPaginationMonitor() else null }
    if (diagnostics != null) {
        NovelPaginationSampling(diagnostics)
        LaunchedEffect(layoutKey, columnWidthPx > 0 && areaHeight > 0) {
            if (columnWidthPx > 0 && areaHeight > 0) diagnostics.layoutChanged()
        }
    }
    LaunchedEffect(geometryKey, columnWidthPx, areaHeight) {
        if (columnWidthPx > 0 && areaHeight > 0) pageCache.retainLayout(geometryKey)
    }

    // 后台结果回到主线程后立即递增版本号，让滚动中的窗口能及时纳入下一章。
    var cacheRevision by remember { mutableIntStateOf(0) }
    var pagerScrolling by remember { mutableStateOf(false) }
    // 用户拖动/惯性滑动期间不接收点击翻页，避免把停止滑动的触摸误当成翻页。
    val turns = remember { NovelPagingTurnState() }
    if (diagnostics != null) {
        LaunchedEffect(pagerScrolling, turns.gestureActive) {
            diagnostics.interaction(pagerScrolling || turns.gestureActive)
        }
    }
    // 连续翻页累计目标：以稳定页标识记录，动画期间再次点击/音量键只改目标，不叠加动画。
    // 换章重定位/恢复尚未就绪时先暂存净翻页方向，就绪后再按顺序套用，避免请求丢失。

    // 三章滚动窗口的中心章节：连续滑动跨入相邻章时在停稳前滚动窗口；
    // Activity 的 chapterIndex 仍是已提交章节，只在停稳回调后更新。
    var windowChapter by remember { mutableIntStateOf(chapterIndex) }
    var lastPropChapter by remember { mutableIntStateOf(chapterIndex) }
    val externalRestore = restore?.chapterIndex == chapterIndex

    // 外部换章（目录、上下章按钮、恢复）时同步窗口中心；自己滑停提交的新章与窗口一致，不打断滚动。
    LaunchedEffect(chapterIndex, externalRestore) {
        val previous = lastPropChapter
        lastPropChapter = chapterIndex
        if (windowChapter == previous || windowChapter == chapterIndex || externalRestore) {
            if (windowChapter != chapterIndex) {
                turns.clear()
                windowChapter = chapterIndex
            }
        }
    }

    // 外部换章时立即以新提交章为中心（不必等 effect 运行一帧），自己滑停提交时保持已滚动窗口。
    val centerChapter =
        if (windowChapter == lastPropChapter || externalRestore) chapterIndex else windowChapter
    if (diagnostics != null) {
        LaunchedEffect(centerChapter) {
            diagnostics.chapterChanged()
        }
    }

    // 窗口三章正文直接向 Activity 按章节下标取已有列表引用，不复制章节或整本书。
    val centerParagraphs =
        if (centerChapter == chapterIndex) paragraphs else paragraphsFor(centerChapter)
    val prevParagraphs = paragraphsFor(centerChapter - 1)
    val nextParagraphs = paragraphsFor(centerChapter + 1)
    val centerContentKey = remember(centerParagraphs) { novelContentKey(centerParagraphs) }
    val prevContentKey = remember(prevParagraphs) { novelContentKey(prevParagraphs) }
    val nextContentKey = remember(nextParagraphs) { novelContentKey(nextParagraphs) }
    // 卷界交给 Activity 切卷，卷内相邻章未完成分页时仍等待预分页。
    val neighbors = novelPagingNeighbors(centerChapter, chapterCount)
    val hasPrevChapter = neighbors.hasPrevChapter
    val hasNextChapter = neighbors.hasNextChapter

    LaunchedEffect(centerChapter, centerContentKey, centerParagraphs.isEmpty()) {
        if (centerParagraphs.isNotEmpty()) pageCache.invalidateChapter(centerChapter, centerContentKey)
    }

    // 中心章与相邻章都只读缓存；所有分页（含首屏与跨章）都在后台完成，主线程不在这里分页。
    val pages =
        remember(layoutKey, centerContentKey, centerParagraphs.isEmpty(), centerChapter, cacheRevision) {
            if (columnWidthPx <= 0 || areaHeight <= 0 || centerParagraphs.isEmpty()) {
                emptyList()
            } else {
                pageCache.grouped(centerChapter, centerContentKey, geometryKey, columns, dualHalfPage)
            }
        }
    val prevPages =
        remember(layoutKey, prevContentKey, prevParagraphs.isEmpty(), centerChapter, cacheRevision) {
            if (columnWidthPx <= 0 || areaHeight <= 0 || prevParagraphs.isEmpty()) {
                emptyList()
            } else {
                pageCache.grouped(centerChapter - 1, prevContentKey, geometryKey, columns, dualHalfPage)
            }
        }
    val nextPages =
        remember(layoutKey, nextContentKey, nextParagraphs.isEmpty(), centerChapter, cacheRevision) {
            if (columnWidthPx <= 0 || areaHeight <= 0 || nextParagraphs.isEmpty()) {
                emptyList()
            } else {
                pageCache.grouped(centerChapter + 1, nextContentKey, geometryKey, columns, dualHalfPage)
            }
        }

    // 逻辑位置绑定：记录当前实际停留的章/页以及已生效的版式/正文键。
    // 外部换章、版式变化、内容变化时据此区分「继续当前页」还是「恢复/重排」。
    var binding by remember { mutableStateOf<NovelPageBinding?>(null) }
    var anchorLocation by remember { mutableStateOf<NovelLocation?>(null) }
    var restoring by remember { mutableStateOf(true) }
    // 正在抑制落位上报的程序化目标原始下标；-1 表示当前没有待落位的程序化定位。
    var programmaticRaw by remember { mutableIntStateOf(-1) }
    // 每个 syncSignature 只执行一次程序化定位，避免手势结束后被旧绑定拉回。
    var appliedSyncSignature by remember { mutableStateOf<String?>(null) }
    // 落位被收集处理后递增，用于取消等待中的延迟定位。
    var userSettleEpoch by remember { mutableIntStateOf(0) }
    var pendingSyncReport by remember { mutableStateOf(false) }
    val settleGate = remember { NovelSettleGate() }

    val window =
        remember(
            centerChapter,
            NovelPageListRef(pages),
            NovelPageListRef(prevPages),
            NovelPageListRef(nextPages),
        ) {
            buildNovelPagingWindow(
                chapterIndex = centerChapter,
                currentPages = pages,
                prevPages = prevPages,
                nextPages = nextPages,
            )
        }

    val restoreForCurrent = restore?.takeIf { it.chapterIndex == chapterIndex }
    val restoreForWindow = restoreForCurrent?.takeIf { it.chapterIndex == centerChapter }
    val bindingMatches =
        binding != null &&
            binding?.chapterIndex == centerChapter &&
            binding?.layoutKey == layoutKey &&
            binding?.contentKey == centerContentKey

    val targetPage: Int =
        when {
            pages.isEmpty() -> 0
            restoreForWindow != null ->
                NovelRestoreResolver.resolvePagedPage(
                    pages = pages,
                    restore = restoreForWindow,
                    chapterIndex = centerChapter,
                    initialPage = initialPage,
                )
            bindingMatches -> binding?.pageIndex?.coerceIn(0, pages.lastIndex) ?: 0
            binding != null && binding?.chapterIndex == centerChapter -> {
                // 同一章换字号/行高/栏宽/双栏或正文变化：按统一位置锚点重新找页
                val anchor = anchorLocation
                if (anchor != null && anchor.chapterIndex == centerChapter) {
                    NovelPaginationCore.pageIndexForLocation(
                        pages = pages,
                        paragraphIndex = anchor.paragraphIndex,
                        charOffset = anchor.charOffset,
                    )
                } else {
                    0
                }
            }
            else ->
                NovelRestoreResolver.resolvePagedPage(
                    pages = pages,
                    restore = null,
                    chapterIndex = centerChapter,
                    initialPage = initialPage,
                )
        }

    val desiredRaw =
        if (pages.isNotEmpty() && window.pageCount > 0) {
            window.rawIndexForCurrentPage(targetPage)
        } else {
            -1
        }
    val syncSignature =
        "$layoutKey|$centerContentKey|$centerChapter|$targetPage|${window.pageCount}|" +
            "${window.currentStartIndex}|${window.prevRunwayCount}|${window.nextRunwayCount}|" +
            "${window.hasNextSlot}|${pages.size}"

    // 每次版式变化/换章都重新读取窗口大小；HorizontalPager 会通过 pageCount lambda 拿到最新值。
    val pagerState = rememberPagerState(initialPage = 0) { window.pageCount.coerceAtLeast(1) }
    // 手指拖动优先级高于程序化动画：一旦用户接管，立即放弃累计目标与暂存翻页。
    val pagerDragged by pagerState.interactionSource.collectIsDraggedAsState()

    val latestWindow by rememberUpdatedState(window)
    val latestLayoutKey by rememberUpdatedState(layoutKey)
    val latestCenterContentKey by rememberUpdatedState(centerContentKey)
    val latestPrevContentKey by rememberUpdatedState(prevContentKey)
    val latestNextContentKey by rememberUpdatedState(nextContentKey)
    val latestParagraphsFor by rememberUpdatedState(paragraphsFor)
    val latestPrefetchTrigger by rememberUpdatedState(
        NovelPrefetchTrigger(
            centerChapter = centerChapter,
            centerKey = centerContentKey,
            prevKey = prevContentKey,
            nextKey = nextContentKey,
            centerReady = centerParagraphs.isNotEmpty(),
            prevReady = prevParagraphs.isNotEmpty(),
            nextReady = nextParagraphs.isNotEmpty(),
        ),
    )
    val latestDesiredRaw by rememberUpdatedState(desiredRaw)
    val latestSyncSignature by rememberUpdatedState(syncSignature)
    val latestRestoreForCurrent by rememberUpdatedState(restoreForCurrent)
    val latestOnPositionSettled by rememberUpdatedState(onPositionSettled)
    val latestOnRestoreConsumed by rememberUpdatedState(onRestoreConsumed)
    val latestOnToggleToolbar by rememberUpdatedState(onToggleToolbar)
    val latestOnPrevChapter by rememberUpdatedState(onPrevChapter)
    val latestOnNextChapter by rememberUpdatedState(onNextChapter)
    val latestParagraphSelectionActive by rememberUpdatedState(paragraphSelectionActive)

    // 三章窗口的后台预分页：经 Activity 正文回调按章节下标取列表引用，每个任务独立创建
    // TextMeasurer，不碰主线程测量器或 Compose 缓存。窗口滚动时保留仍在窗口内的在途任务，
    // 取消离开窗口的任务；结果回主线程后写入有界缓存并立即驱动窗口读取，不在跨章处同步分页。
    val latestGeometryKey by rememberUpdatedState(geometryKey)
    LaunchedEffect(geometryKey) {
        val jobs = mutableMapOf<Int, Job>()
        val jobContentKeys = mutableMapOf<Int, String>()
        snapshotFlow { latestPrefetchTrigger }.collect { trigger ->
            val center = trigger.centerChapter
            if (columnWidthPx <= 0 || areaHeight <= 0) return@collect
            val keep = (center - 1)..(center + 1)
            val staleChapters = jobs.keys.filter { it !in keep }
            for (chapter in staleChapters) {
                jobs.remove(chapter)?.cancel()
                jobContentKeys.remove(chapter)
            }
            for (chapter in intArrayOf(center - 1, center, center + 1)) {
                if (chapter < 0) continue
                val chapterParagraphs = latestParagraphsFor(chapter)
                if (chapterParagraphs.isEmpty()) continue
                val chapterContentKey =
                    when (chapter) {
                        center -> trigger.centerKey
                        center - 1 -> trigger.prevKey
                        center + 1 -> trigger.nextKey
                        else -> novelContentKey(chapterParagraphs)
                    }
                val activeJob = jobs[chapter]
                if (activeJob != null && activeJob.isActive && jobContentKeys[chapter] == chapterContentKey) {
                    continue
                }
                if (activeJob != null) {
                    activeJob.cancel()
                    jobs.remove(chapter)
                    jobContentKeys.remove(chapter)
                }
                val cached = pageCache.get(chapter, chapterContentKey, geometryKey) != null
                diagnostics?.windowLookup(cached)
                if (cached) continue
                jobContentKeys[chapter] = chapterContentKey
                jobs[chapter] =
                    launch {
                        val started = if (diagnostics != null) System.nanoTime() else 0L
                        var outcome = BuildOutcome.FAILED
                        try {
                            val result =
                                paginateOffMain(
                                    paragraphs = chapterParagraphs,
                                    fontResolver = fontResolver,
                                    density = density,
                                    layoutDirection = layoutDirection,
                                    style = textStyle,
                                    columnWidthPx = measureWidthPx,
                                    columnHeightPx = areaHeight,
                                    paragraphSpacingPx = paragraphSpacingPx,
                                    indent = typography.firstLineIndent,
                                )
                            outcome = BuildOutcome.COMPLETE
                            if (latestGeometryKey != geometryKey) return@launch
                            if (pageCache.get(chapter, chapterContentKey, geometryKey) == null) {
                                pageCache.put(chapter, chapterContentKey, geometryKey, result)
                                cacheRevision++
                            }
                        } catch (cancelled: CancellationException) {
                            outcome = BuildOutcome.CANCELLED
                            throw cancelled
                        } finally {
                            if (diagnostics != null) {
                                diagnostics.buildFinished(System.nanoTime() - started, outcome)
                            }
                            if (jobContentKeys[chapter] == chapterContentKey) {
                                jobs.remove(chapter)
                                jobContentKeys.remove(chapter)
                            }
                        }
                    }
            }
        }
    }

    // 把逻辑目标固化成 binding/anchor：外部换章、版式重排、内容变化与恢复都走这里。
    LaunchedEffect(centerChapter, layoutKey, centerContentKey, pages.isEmpty(), targetPage, restoreForWindow) {
        if (pages.isEmpty()) return@LaunchedEffect
        val page = targetPage.coerceIn(0, pages.lastIndex)
        val current = binding
        val restoreLoc = restoreForWindow?.location?.takeIf { it.chapterIndex == centerChapter }
        val same =
            current != null &&
                current.chapterIndex == centerChapter &&
                current.layoutKey == layoutKey &&
                current.contentKey == centerContentKey &&
                current.pageIndex == page
        if (same) {
            if (restoreLoc != null) {
                if (anchorLocation != restoreLoc) anchorLocation = restoreLoc
                settleGate.reset()
                turns.clear()
                restoring = true
                pendingSyncReport = true
            }
            return@LaunchedEffect
        }
        // 外部换章、重排或恢复：旧窗口里的翻页目标和暂存方向已失效，直接清空。
        turns.clear()
        val previous = current
        val externalChapter = previous == null || previous.chapterIndex != centerChapter
        val sameChapterReflow =
            previous != null &&
                previous.chapterIndex == centerChapter &&
                (previous.layoutKey != layoutKey || previous.contentKey != centerContentKey)
        val pageStart = NovelPaginationCore.pageStartLocation(centerChapter, pages[page])
        when {
            restoreLoc != null -> anchorLocation = restoreLoc
            externalChapter -> anchorLocation = pageStart
            sameChapterReflow -> {
                if (anchorLocation?.chapterIndex != centerChapter) anchorLocation = pageStart
            }
            else -> anchorLocation = pageStart
        }
        if (restoreLoc != null) settleGate.reset()
        binding = NovelPageBinding(centerChapter, layoutKey, centerContentKey, page)
        restoring = true
        pendingSyncReport = true
    }

    // 程序化定位：每个 syncSignature 只在空闲时执行一次；手势或落位处理期间不消费签名。
    // 窗口平移时仍在布局前立即把 Pager 原始下标校正到新窗口。
    SideEffect {
        if (desiredRaw < 0 || window.pageCount <= 0) {
            programmaticRaw = -1
            appliedSyncSignature = null
            return@SideEffect
        }
        if (syncSignature == appliedSyncSignature) return@SideEffect
        if (pagerState.isScrollInProgress || pagerScrolling || pagerDragged || turns.target != null) {
            return@SideEffect
        }
        appliedSyncSignature = syncSignature
        if (pagerState.currentPage == desiredRaw) {
            programmaticRaw = -1
        } else {
            programmaticRaw = desiredRaw
            pagerState.requestScrollToPage(desiredRaw)
        }
    }

    val settleEpoch = userSettleEpoch
    LaunchedEffect(pagerState, desiredRaw, syncSignature, settleEpoch, turns.target) {
        if (desiredRaw < 0 || pages.isEmpty() || window.pageCount <= 0) return@LaunchedEffect
        if (turns.target != null) return@LaunchedEffect
        if (syncSignature == appliedSyncSignature) return@LaunchedEffect
        if (!pagerState.isScrollInProgress && !pagerScrolling && pagerState.currentPage == desiredRaw) {
            appliedSyncSignature = syncSignature
            programmaticRaw = -1
            return@LaunchedEffect
        }
        if (pagerState.isScrollInProgress || pagerScrolling || turns.target != null) {
            snapshotFlow {
                pagerState.isScrollInProgress || pagerScrolling || turns.target != null
            }.first { !it }
        }
        // 等待期间若已有真实手势落位，旧目标已失效，交给新绑定后的重组处理。
        if (userSettleEpoch != settleEpoch) return@LaunchedEffect
        if (latestDesiredRaw != desiredRaw || latestSyncSignature != syncSignature) return@LaunchedEffect
        if (syncSignature == appliedSyncSignature) return@LaunchedEffect
        if (pagerState.isScrollInProgress || pagerScrolling || turns.target != null) return@LaunchedEffect
        appliedSyncSignature = syncSignature
        if (pagerState.currentPage == desiredRaw) {
            programmaticRaw = -1
            return@LaunchedEffect
        }
        programmaticRaw = desiredRaw
        pagerState.requestScrollToPage(desiredRaw)
    }

    // 用户滑停后的落位处理：连续滑动跨入相邻章时在停稳前滚动三章窗口，停稳后才提交进度；
    // 程序化定位期间（restoring / pendingSyncReport / programmaticRaw）与连续翻页动画期间
    // 不把中间页当用户落位，避免在快速连翻时于章界中途重置 Pager。
    // 同一收集器同步刷新顶栏/胶囊的最近页显示；窗口或目标变化只更新显示，不触发落位提交。
    LaunchedEffect(pagerState) {
        var lastSettleInput: Triple<Int, Boolean, NovelPageKey?>? = null
        var lastObservedWindow: NovelPagingWindow? = null
        var lastWindow: NovelPagingWindow? = null
        var lastRaw = -1
        var lastKey: NovelPageKey? = null
        // 窗口滚动或预取增页后，Pager 可能尚未按稳定 key 重映射 raw 下标；短暂按 key 解析。
        var staleKey: NovelPageKey? = null
        var staleRaw = -1

        fun rollWindowIfNeeded(
            win: NovelPagingWindow,
            entry: NovelWindowEntry,
        ) {
            if (entry.chapterIndex == win.chapterIndex) return
            val targetContentKey =
                when (entry.chapterIndex) {
                    win.chapterIndex - 1 -> latestPrevContentKey
                    win.chapterIndex + 1 -> latestNextContentKey
                    else -> return
                }
            windowChapter = entry.chapterIndex
            binding =
                NovelPageBinding(
                    chapterIndex = entry.chapterIndex,
                    layoutKey = latestLayoutKey,
                    contentKey = targetContentKey,
                    pageIndex = entry.pageIndex,
                )
            anchorLocation = NovelPaginationCore.pageStartLocation(entry.chapterIndex, entry.page)
        }

        snapshotFlow {
            NovelPagerObservation(
                raw = pagerState.currentPage,
                scrolling = pagerState.isScrollInProgress,
                target = turns.target,
                window = latestWindow,
                desiredRaw = latestDesiredRaw,
                preferTarget = restoring || pendingSyncReport || programmaticRaw >= 0,
            )
        }.collect { observation ->
            val win = observation.window
            val raw = observation.raw
            val scrolling = observation.scrolling
            val target = observation.target
            var entry = win.entryAt(raw)
            val stale = staleKey
            val previous = lastKey
            if (stale != null) {
                if (raw == staleRaw) {
                    val mappedRaw = win.rawIndexFor(stale)
                    if (mappedRaw != null && win.keyAt(raw) != stale) {
                        entry = win.entryAt(mappedRaw)
                    } else {
                        staleKey = null
                        staleRaw = -1
                    }
                } else {
                    staleKey = null
                    staleRaw = -1
                }
            } else if (win !== lastWindow && raw == lastRaw && previous != null && entry?.key != previous) {
                val mappedRaw = win.rawIndexFor(previous)
                if (mappedRaw != null && mappedRaw != raw) {
                    entry = win.entryAt(mappedRaw)
                    staleKey = previous
                    staleRaw = raw
                }
            }
            lastWindow = win
            lastRaw = raw
            lastKey = entry?.key

            // 与底部胶囊共用同一显示真源：滑动/动画与普通落位取最近页，程序化定位尚未完成时显示目标页。
            val displayRaw =
                if (scrolling || !observation.preferTarget) raw else observation.desiredRaw
            displayState.entry =
                if (displayRaw == raw) entry else win.entryAt(displayRaw)

            val settleInput = Triple(raw, scrolling, target)
            val windowChanged = win !== lastObservedWindow
            lastObservedWindow = win
            if (!windowChanged && settleInput == lastSettleInput) return@collect
            lastSettleInput = settleInput
            pagerScrolling = scrolling
            if (scrolling) {
                // 手势开始：取消尚未落位的程序化同步，停稳后重新校正或交给用户落位。
                programmaticRaw = -1
                appliedSyncSignature = null
                if (entry != null && !restoring && !pendingSyncReport) {
                    rollWindowIfNeeded(win, entry)
                }
                return@collect
            }
            if (entry != null && !restoring && !pendingSyncReport && programmaticRaw < 0) {
                rollWindowIfNeeded(win, entry)
            }
            if (target != null) {
                // 还有累计目标未落位：这次空闲只是动画切换的间隙，不提前换章/上报。
                // 已到达目标时在这里同步清空并继续落位，避免绑定与窗口重定位之间出现空档。
                if (entry?.key != target) return@collect
                turns.arrived(target)
            }
            if (restoring || pendingSyncReport) return@collect
            if (programmaticRaw >= 0) {
                if (raw == programmaticRaw) programmaticRaw = -1
                return@collect
            }
            if (win.pageCount <= 0 || entry == null) return@collect
            userSettleEpoch++
            val layout = latestLayoutKey
            val targetContentKey =
                when (entry.chapterIndex) {
                    win.chapterIndex -> latestCenterContentKey
                    win.chapterIndex - 1 -> latestPrevContentKey
                    win.chapterIndex + 1 -> latestNextContentKey
                    else -> latestCenterContentKey
                }
            val location = NovelPaginationCore.pageStartLocation(entry.chapterIndex, entry.page)
            binding = NovelPageBinding(entry.chapterIndex, layout, targetContentKey, entry.pageIndex)
            anchorLocation = location
            val sig =
                "$layout|$targetContentKey|${entry.chapterIndex}|${entry.pageIndex}|" +
                    "${entry.pageIndex}|0"
            if (settleGate.shouldEmit(sig)) {
                latestOnPositionSettled(
                    NovelSettledPosition(
                        location = location,
                        pageIndex = entry.pageIndex,
                        pageTotal = entry.pageCount,
                        legacyIndex = entry.pageIndex,
                        legacyOffset = 0,
                    ),
                )
            }
        }
    }

    // 程序化定位完成后的上报：换章、重排、首次进入都等 Pager 真正落到目标页再报告，
    // 恢复请求则由恢复 effect 在消费 pending 后上报，避免恢复期间写入被忽略或覆盖旧进度。
    LaunchedEffect(
        pagerState,
        pendingSyncReport,
        desiredRaw,
        syncSignature,
        restoreForCurrent,
        pages.isEmpty(),
        turns.target,
    ) {
        if (!pendingSyncReport) return@LaunchedEffect
        if (pages.isEmpty() || desiredRaw < 0) return@LaunchedEffect
        snapshotFlow {
            Triple(pagerState.currentPage, pagerState.isScrollInProgress, turns.target)
        }.first { (raw, scrolling, target) -> !scrolling && target == null && raw == desiredRaw }
        if (latestDesiredRaw != desiredRaw || latestSyncSignature != syncSignature) return@LaunchedEffect
        val pendingRestore = latestRestoreForCurrent
        programmaticRaw = -1
        pendingSyncReport = false
        if (pendingRestore != null) return@LaunchedEffect
        val win = latestWindow
        val chapter = win.chapterIndex
        val entry = win.entryAt(desiredRaw)
        if (entry == null) {
            restoring = false
            return@LaunchedEffect
        }
        val layout = latestLayoutKey
        val content = latestCenterContentKey
        if (entry.chapterIndex == chapter) {
            val anchor = anchorLocation
            val location =
                if (anchor != null && anchor.chapterIndex == chapter) {
                    anchor
                } else {
                    NovelPaginationCore.pageStartLocation(chapter, entry.page)
                }
            val sig = "$layout|$content|$chapter|${entry.pageIndex}|${entry.pageIndex}|0"
            if (settleGate.shouldEmit(sig)) {
                latestOnPositionSettled(
                    NovelSettledPosition(
                        location = location,
                        pageIndex = entry.pageIndex,
                        pageTotal = entry.pageCount,
                        legacyIndex = entry.pageIndex,
                        legacyOffset = 0,
                    ),
                )
            }
        }
        restoring = false
    }

    // 恢复位置真正落位后再消费 pending，并在消费后上报一次目标位置，
    // 这样换章/切模式恢复后进度立刻落到新章节，而不是停留在旧章节或把位置写回 0。
    LaunchedEffect(
        pagerState,
        restoreForCurrent,
        desiredRaw,
        syncSignature,
        pages.isEmpty(),
        binding,
        programmaticRaw,
        pendingSyncReport,
        restoring,
        pagerScrolling,
        turns.target,
    ) {
        val pending = restoreForCurrent ?: return@LaunchedEffect
        if (pages.isEmpty() || desiredRaw < 0) return@LaunchedEffect
        if (
            pendingSyncReport ||
            programmaticRaw >= 0 ||
            pagerState.isScrollInProgress ||
            pagerScrolling ||
            turns.target != null
        ) {
            return@LaunchedEffect
        }
        if (pagerState.currentPage != desiredRaw) return@LaunchedEffect
        val currentBinding = binding
        val expectedPage = targetPage.coerceIn(0, pages.lastIndex)
        if (
            currentBinding == null ||
            currentBinding.chapterIndex != centerChapter ||
            currentBinding.layoutKey != layoutKey ||
            currentBinding.contentKey != centerContentKey ||
            currentBinding.pageIndex != expectedPage
        ) {
            return@LaunchedEffect
        }
        if (latestRestoreForCurrent != pending) return@LaunchedEffect
        val win = latestWindow
        val chapter = win.chapterIndex
        val entry = win.entryAt(desiredRaw) ?: return@LaunchedEffect
        val layout = latestLayoutKey
        val content = latestCenterContentKey
        val anchor = anchorLocation
        val location =
            if (anchor != null && anchor.chapterIndex == chapter) {
                anchor
            } else {
                NovelPaginationCore.pageStartLocation(chapter, entry.page)
            }
        settleGate.reset()
        restoring = false
        latestOnRestoreConsumed()
        val sig = "$layout|$content|$chapter|${entry.pageIndex}|${entry.pageIndex}|0"
        if (settleGate.shouldEmit(sig)) {
            latestOnPositionSettled(
                NovelSettledPosition(
                    location = location,
                    pageIndex = entry.pageIndex,
                    pageTotal = entry.pageCount,
                    legacyIndex = entry.pageIndex,
                    legacyOffset = 0,
                ),
            )
        }
    }

    fun currentLogicalPageKey(): NovelPageKey? {
        val current = binding
        if (
            current != null &&
            current.chapterIndex == centerChapter &&
            current.layoutKey == layoutKey &&
            current.contentKey == centerContentKey
        ) {
            return NovelPageKey(current.chapterIndex, current.pageIndex)
        }
        return window.entryAt(pagerState.currentPage)?.key
    }

    fun canTurnNow(): Boolean =
        !latestParagraphSelectionActive &&
            pages.isNotEmpty() &&
            window.pageCount > 0 &&
            !restoring &&
            !pendingSyncReport &&
            programmaticRaw < 0 &&
            !pagerDragged &&
            !turns.gestureActive &&
            (!pagerScrolling || turns.target != null) &&
            binding != null &&
            binding?.chapterIndex == centerChapter &&
            binding?.layoutKey == layoutKey &&
            binding?.contentKey == centerContentKey

    fun turnContext(key: NovelPageKey) = NovelTurnContext(window, key, hasPrevChapter, hasNextChapter, hasPrevVolume, hasNextVolume)

    fun applyTurnRequest(direction: Int) {
        // 选区打开期间不累积也不执行翻页请求，避免关闭弹窗后补翻。
        if (latestParagraphSelectionActive) return
        if (pages.isEmpty() || window.pageCount <= 0) return
        // 首次恢复尚未建立绑定时忽略点击，避免把加载中的点击误当成翻页。
        if (restoring && binding == null) return
        // 用户正在拖动或惯性滑动时忽略点击/音量键，避免与手势竞争或产生幻影翻页。
        if (turns.gestureActive) return
        if (!canTurnNow()) {
            turns.queue(direction)
            return
        }
        val settledKey = currentLogicalPageKey() ?: return
        val chapterDelta = turns.request(turnContext(settledKey), direction)
        if (chapterDelta != 0) {
            if (chapterDelta < 0) latestOnPrevChapter() else latestOnNextChapter()
        }
    }

    // 点击、音量键共用的翻页动作：累计到同一个目标页，由下面的单个动画 effect 驱动。
    val turnPage: (Int) -> Unit = { direction ->
        // 切卷时仍显示旧正文，反向点击要交给切卷请求处理，不能在旧卷中继续翻页。
        if (loading) {
            if (direction < 0) latestOnPrevChapter() else latestOnNextChapter()
        } else {
            applyTurnRequest(direction)
        }
    }
    val latestTurnPage = rememberUpdatedState(turnPage)
    val timedTouchGate = remember { NovelAutoScrollTouchGate() }
    val latestStopTimed by rememberUpdatedState(onStopTimed)
    val latestIsTimedActive by rememberUpdatedState(isTimedActive)
    val latestTimedInteraction by rememberUpdatedState(onTimedInteraction)

    // 仅运行定时时观察停稳状态，普通翻页不额外读取 Pager 页号。
    if (timedRunning) {
        fun timedDecision(): NovelTimedDecision {
            val entry = window.entryAt(pagerState.currentPage)
            val current = binding
            val matches =
                entry != null &&
                    current != null &&
                    entry.chapterIndex == centerChapter &&
                    current.chapterIndex == centerChapter &&
                    current.layoutKey == layoutKey &&
                    current.contentKey == centerContentKey &&
                    current.pageIndex == entry.pageIndex
            val busy =
                !canTurnNow() || turns.target != null || pagerState.isScrollInProgress ||
                    pagerScrolling || programmaticRaw >= 0
            val hasNext = entry != null && (entry.pageIndex < entry.pageCount - 1 || nextParagraphs.isNotEmpty())
            return novelTimedDecision(matches, busy, hasNext)
        }

        val decision = timedDecision()
        val key = if (decision == NovelTimedDecision.TURN) window.entryAt(pagerState.currentPage)?.key else null
        val latestDecision by rememberUpdatedState<() -> NovelTimedDecision> { timedDecision() }
        val latestTimedTurn by rememberUpdatedState<(NovelPageKey?) -> Unit> { expected ->
            if (latestIsTimedActive() &&
                window.entryAt(pagerState.currentPage)?.key == expected &&
                timedDecision() == NovelTimedDecision.TURN
            ) {
                applyTurnRequest(1)
                latestTimedInteraction()
            }
        }
        LaunchedEffect(decision, key, timedSeconds) {
            when (decision) {
                NovelTimedDecision.WAIT -> {
                    // 窗口平移与恢复可能短暂失配，超时后结束本轮，避免永久运行。
                    delay(NOVEL_TIMED_SETTLE_TIMEOUT_MS)
                    if (latestIsTimedActive() && latestDecision() == NovelTimedDecision.WAIT) latestStopTimed()
                }
                NovelTimedDecision.STOP -> if (latestIsTimedActive()) latestStopTimed()
                NovelTimedDecision.TURN -> {
                    delay(timedSeconds.coerceIn(ReaderSetting.NOVEL_TIMED_MIN, ReaderSetting.NOVEL_TIMED_MAX) * 1000L)
                    // 手动输入可能在等待期间到达，必须再次核对目标与互斥状态。
                    latestTimedTurn(key)
                }
            }
        }
    }

    NovelPagedInputEffects(
        pagerKey = pagerState,
        turns = turns,
        dragged = pagerDragged,
        scrolling = pagerScrolling,
        selection = paragraphSelectionActive,
        registerKeyHandler = onRegisterKeyHandler,
        onTurn = latestTurnPage,
    )

    // 换章重定位/恢复完成后，按净方向消费等待中的点击/音量键请求。
    LaunchedEffect(
        turns.queued,
        window,
        centerChapter,
        layoutKey,
        centerContentKey,
        hasPrevChapter,
        hasNextChapter,
        hasPrevVolume,
        hasNextVolume,
        pages.isEmpty(),
        binding,
        restoring,
        pendingSyncReport,
        programmaticRaw,
        pagerScrolling,
        pagerDragged,
        turns.gestureActive,
        turns.target,
        turns.overflow,
        paragraphSelectionActive,
    ) {
        if (turns.queued == 0) return@LaunchedEffect
        if (!canTurnNow()) return@LaunchedEffect
        val settledKey = currentLogicalPageKey() ?: return@LaunchedEffect
        val chapterDelta = turns.drain(turnContext(settledKey))
        if (chapterDelta != 0) {
            if (chapterDelta < 0) latestOnPrevChapter() else latestOnNextChapter()
        }
    }

    // 单一翻页动画：目标变化会取消旧 effect 并从当前位置转向新目标，不叠加多个动画。
    // 正常到达目标后由落位收集器同步清空目标并上报/换章，避免中途被旧绑定拉回。
    LaunchedEffect(
        turns.target,
        window,
        centerChapter,
        layoutKey,
        centerContentKey,
        restoring,
        pendingSyncReport,
        programmaticRaw,
        pagerDragged,
        turns.gestureActive,
        paragraphSelectionActive,
    ) {
        val targetKey = turns.target ?: return@LaunchedEffect
        if (restoring || pendingSyncReport || pagerDragged || turns.gestureActive || paragraphSelectionActive) {
            return@LaunchedEffect
        }
        val targetRaw = window.rawIndexFor(targetKey) ?: return@LaunchedEffect
        val alreadyThere =
            pagerState.currentPage == targetRaw && pagerState.currentPageOffsetFraction == 0f
        if (alreadyThere) return@LaunchedEffect
        if (programmaticRaw >= 0) return@LaunchedEffect
        var completed = false
        try {
            pagerState.animateScrollToPage(
                page = targetRaw,
                animationSpec =
                    tween(
                        durationMillis = PAGE_TURN_ANIMATION_MS,
                        easing = FastOutSlowInEasing,
                    ),
            )
            completed = true
        } finally {
            // 目标被新点击替换时保留新目标；窗口滚动导致 effect 重启且目标仍在新窗口时也保留，
            // 让新 effect 继续动画；被触摸/手势打断或目标已离开窗口时清空以免卡死。
            if (!completed && turns.target == targetKey) {
                val keepTarget =
                    !pagerDragged &&
                        !turns.gestureActive &&
                        !restoring &&
                        !pendingSyncReport &&
                        !latestParagraphSelectionActive &&
                        latestWindow.rawIndexFor(targetKey) != null
                turns.interrupted(targetKey, keepTarget)
            }
        }
    }

    // 跑道用尽或换章重定位后，继续消费 overflow 中暂存的翻页方向；
    // 相邻章尚未预分页完成时保持等待，等窗口跑道补齐后自动继续。
    LaunchedEffect(
        turns.overflow,
        turns.target,
        window,
        centerChapter,
        layoutKey,
        centerContentKey,
        hasPrevChapter,
        hasNextChapter,
        binding,
        restoring,
        pendingSyncReport,
        programmaticRaw,
        pagerScrolling,
        turns.queued,
        pagerDragged,
        turns.gestureActive,
        paragraphSelectionActive,
    ) {
        if (turns.overflow == 0 || turns.target != null || turns.queued != 0) return@LaunchedEffect
        if (pages.isEmpty() || window.pageCount <= 0) return@LaunchedEffect
        if (
            restoring ||
            pendingSyncReport ||
            programmaticRaw >= 0 ||
            pagerScrolling ||
            pagerDragged ||
            turns.gestureActive ||
            paragraphSelectionActive
        ) {
            return@LaunchedEffect
        }
        val currentBinding = binding ?: return@LaunchedEffect
        if (
            currentBinding.chapterIndex != centerChapter ||
            currentBinding.layoutKey != layoutKey ||
            currentBinding.contentKey != centerContentKey
        ) {
            return@LaunchedEffect
        }
        val desired = desiredRaw
        if (desired < 0 || pagerState.currentPage != desired) return@LaunchedEffect
        val settledKey =
            window.entryAt(desired)?.key
                ?: NovelPageKey(currentBinding.chapterIndex, currentBinding.pageIndex)
        val chapterDelta = turns.resume(turnContext(settledKey))
        if (turns.target == null && chapterDelta != 0) {
            if (chapterDelta < 0) latestOnPrevChapter() else latestOnNextChapter()
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .pointerInput(timedTouchGate) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val wasRunning = latestIsTimedActive()
                        timedTouchGate.onBodyTouch(wasRunning)
                        if (wasRunning) latestStopTimed()
                    }
                }.novelPagedTapInput(
                    pagerKey = pagerState,
                    tapToPage = tapToPage,
                    tapZones = tapZones,
                    selectionActive = { latestParagraphSelectionActive },
                    consumeSuppressedTap = { timedTouchGate.consumeSuppressedTap() },
                    toggleToolbar = { latestOnToggleToolbar() },
                    onTurn = { latestTurnPage.value.invoke(it) },
                ),
    ) {
        if (pages.isNotEmpty() && window.pageCount > 0) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !loading && !paragraphSelectionActive,
                // Pager key 必须是 Android 可保存的稳定 Long（章节与页号打包），不能用自定义数据类
                key = { index -> window.stableKeyAt(index) ?: (Long.MIN_VALUE + index.toLong()) },
                flingBehavior =
                    PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                        snapAnimationSpec =
                            tween(
                                durationMillis = PAGER_SNAP_ANIMATION_MS,
                                easing = FastOutSlowInEasing,
                            ),
                    ),
            ) { index ->
                val entry = window.entryAt(index)
                if (entry != null) {
                    NovelPageView(
                        page = entry.page,
                        columnSlots = columns,
                        chapterIndex = entry.chapterIndex,
                        typography = typography,
                        palette = palette,
                        textStyle = textStyle,
                        density = density,
                        onParagraphSelected = onParagraphSelected,
                        // 转屏/分屏后可用区会变，这里跟着更新才能重新分页
                        onAreaChanged = { width, height ->
                            if (width > 0 && height > 0) {
                                areaWidth = width
                                areaHeight = height
                            }
                        },
                    )
                }
            }

            // 页码胶囊：逐页模式下比「已读百分比」更有用，压在右下角不挡正文
            NovelPagedCapsule(
                displayState = displayState,
                palette = palette,
                density = density,
            )
        } else {
            // 探针：用与正文完全相同的内边距量出可用区，量到就重新分页
            // 背景色与遮罩由外层阅读界面统一绘制，这里保持透明以免遮住背景图
            Box(modifier = Modifier.fillMaxSize()) {
                PageContentArea(
                    sidePadding = typography.sidePadding,
                    onSizeChanged = { width, height ->
                        areaWidth = width
                        areaHeight = height
                    },
                ) { }
            }
        }
    }
}

/** 页码胶囊：只读取共享显示状态，把翻页重组限制在这一小块区域。 */
@Composable
private fun BoxScope.NovelPagedCapsule(
    displayState: NovelPagedDisplayState,
    palette: NovelPalette,
    density: Density,
) {
    val currentEntry = displayState.entry
    Text(
        text =
            if (currentEntry != null) {
                "${currentEntry.pageIndex + 1} / ${currentEntry.pageCount}"
            } else {
                ""
            },
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = palette.text.copy(alpha = 0.5f),
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 12.dp,
                    bottom =
                        with(density) {
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        } + 6.dp,
                ),
    )
}

/**
 * 后台预分页入口：在 Default 调度器内创建独立的 TextMeasurer。
 *
 * 每个任务只使用自己的测量器与内部缓存，绝不把主线程测量器或页面缓存带进后台线程；
 * 段落间检查任务存活，取消后尽快退出。
 */
private suspend fun paginateOffMain(
    paragraphs: List<String>,
    fontResolver: FontFamily.Resolver,
    density: Density,
    layoutDirection: LayoutDirection,
    style: TextStyle,
    columnWidthPx: Int,
    columnHeightPx: Int,
    paragraphSpacingPx: Float,
    indent: Boolean,
): List<NovelPage> =
    withContext(Dispatchers.Default) {
        val job = coroutineContext[Job]
        val measurer = TextMeasurer(fontResolver, density, layoutDirection)
        val adapter =
            NovelParagraphMeasurer { displayText, maxWidthPx ->
                if (job != null && !job.isActive) {
                    throw CancellationException("小说相邻章预分页已取消")
                }
                val layout =
                    measurer.measure(
                        text = AnnotatedString(displayText),
                        style = style,
                        constraints = Constraints(maxWidth = maxWidthPx),
                    )
                NovelPaginator.measuredParagraphFromLayout(layout)
            }
        NovelPaginationCore.paginate(
            paragraphs = paragraphs,
            measurer = adapter,
            columnWidthPx = columnWidthPx,
            columnHeightPx = columnHeightPx,
            columns = 1,
            paragraphSpacingPx = paragraphSpacingPx,
            indent = indent,
        )
    }

/** 渲染一页：若干栏并排，每栏按自己的真实高度裁剪。 */
@Composable
private fun NovelPageView(
    page: NovelPage,
    columnSlots: Int,
    chapterIndex: Int,
    typography: NovelTypography,
    palette: NovelPalette,
    textStyle: TextStyle,
    density: Density,
    onParagraphSelected: (NovelParagraphTarget) -> Unit,
    onAreaChanged: ((width: Int, height: Int) -> Unit)? = null,
) {
    // 正文颜色变化时复用同一份样式，避免每个段落块在重组时重复复制样式。
    val bodyTextStyle =
        remember(textStyle, palette.text) {
            textStyle.copy(color = palette.text)
        }
    val firstLineIndent = typography.firstLineIndent
    PageContentArea(sidePadding = typography.sidePadding, onSizeChanged = onAreaChanged) {
        Row(modifier = Modifier.fillMaxSize()) {
            page.columns.forEachIndexed { columnIndex, column ->
                if (columnIndex > 0) Spacer(modifier = Modifier.width(COLUMN_GUTTER))
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            // 裁到这一栏的**真实高度**，而不是整个可用区。
                            // 本栏最后一个切分点早于一栏高度时，下面会空出一截，
                            // 裁到可用区就会把下一栏（或下一页）的首行露出来再截半行，
                            // 于是同一行在本栏半截、在下一栏/下一页完整各出现一次。
                            .height(with(density) { column.height.toDp() })
                            .clipToBounds(),
                ) {
                    column.blocks.forEach { block ->
                        // 注册排版文本本身，选区触发后由共享回调还原正文；空白段不注册。
                        val selectionModifier =
                            if (block.text.isNotBlank()) {
                                Modifier.novelParagraphSelection(
                                    text = block.text,
                                    onSelect = {
                                        onParagraphSelected(
                                            novelPagedSelectionTarget(
                                                chapterIndex,
                                                block,
                                                firstLineIndent,
                                            ),
                                        )
                                    },
                                )
                            } else {
                                Modifier
                            }
                        Text(
                            text = block.text,
                            style = bodyTextStyle,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    // 整段按它在整章里的位置摆放，超出本栏的部分由上层裁掉
                                    .offset {
                                        IntOffset(0, (block.top - column.top).roundToInt())
                                    }.then(selectionModifier),
                        )
                    }
                }
            }
            // 章末仅有一栏时仍保留双栏栏宽，避免正文突然拉伸。
            repeat((columnSlots - page.columns.size).coerceAtLeast(0)) {
                Spacer(modifier = Modifier.width(COLUMN_GUTTER))
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * 还原供复制使用的段落正文：仅在启用首行缩进且渲染文本带有分页附加的固定前缀时剥离一次。
 *
 * 分页阶段把两个全角空格并入排版文本，这里只处理该固定前缀；
 * 原文自带的全角空格、普通空格与换行均原样保留，不做 trim 或重复剥离。
 */
internal fun stripNovelParagraphIndent(
    text: String,
    firstLineIndent: Boolean,
): String =
    if (firstLineIndent && text.startsWith(NOVEL_FIRST_LINE_INDENT)) {
        text.removePrefix(NOVEL_FIRST_LINE_INDENT)
    } else {
        text
    }

/**
 * 正文区域：唯一的「可用区」定义处。
 *
 * 内边距写在这里，[onSizeChanged] 报出的就是扣掉内边距和系统栏之后的真实可用尺寸；
 * 分页用它、渲染也用它，两者不可能再对不上。
 */
@Composable
private fun PageContentArea(
    sidePadding: Int,
    onSizeChanged: ((width: Int, height: Int) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(
                    start = sidePadding.dp,
                    end = sidePadding.dp,
                    top = statusBar + PAGE_EDGE_PADDING,
                    bottom = navBar + PAGE_EDGE_PADDING,
                ).then(
                    if (onSizeChanged == null) {
                        Modifier
                    } else {
                        Modifier.onSizeChanged { onSizeChanged(it.width, it.height) }
                    },
                ),
    ) {
        content()
    }
}

/** 分页结果缓存保留的章数：够覆盖当前章与相邻章，又不会无限增长 */
private const val PAGE_CACHE_LIMIT = 8

/** 分页器启用首行缩进时并入 block.text 的固定前缀，与 NovelPaginationCore 的文本构造保持一致。 */
private const val NOVEL_FIRST_LINE_INDENT = "\u3000\u3000"

/** 点击/音量键翻页动画时长：短促跟手，快速连翻时由新目标直接改向 */
private const val PAGE_TURN_ANIMATION_MS = 180

/** 手指滑动松手后的吸附动画时长：快速归位到目标页，不拖泥带水 */
private const val PAGER_SNAP_ANIMATION_MS = 220

/** 两栏之间要留够空白，否则会读成一段 */
private val COLUMN_GUTTER = 32.dp

/** 正文与状态栏/导航栏之间再留一点呼吸，避免第一行贴着系统栏 */
private val PAGE_EDGE_PADDING = 8.dp
