package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 逐页模式的正文区。
 *
 * 排版与切分交给 [NovelPaginator]，本组件负责把某一页的栏摆出来、裁掉溢出并处理手势：
 * 点中间切工具栏，点左/右三分之一上一页/下一页，到头了换章；音量键同理。
 *
 * 四个关键点：
 * 1. **可用区域从渲染正文的那个 Column 上量**，不要用外层尺寸再自己扣状态栏/内边距。
 *    外层尺寸和真实正文区之间隔着内边距与系统栏，估错一点就会少装好几行。
 * 2. **一栏摆的是完整段落，不是切开的片段**，靠裁剪露出该栏的部分。段落只排版一次，
 *    行距与段间距不会因为切片而重复计算，栏底既不会空一大块，也不会切到半个字。
 * 3. **栏宽先定下来再测量**：分两栏时正文宽度是「(可用宽 − 栏间距) / 2」，
 *    测量和渲染必须用同一个宽度，否则换行位置不同，高度全错。
 * 4. **相邻章节在空闲时预分页**：换章页直接画相邻章的真实页面，
 *    翻过章界看到的就是下一章的第一页，而不是一个"上一章 / 下一章"的过渡页。
 */
@Composable
internal fun NovelPagedContent(
    paragraphs: List<String>,
    chapterIndex: Int,
    typography: NovelTypography,
    palette: NovelPalette,
    /** 是否允许分两栏；真正分不分还要看屏幕尺寸 */
    dualColumn: Boolean,
    /** 进入本章时要落到的页（章内进度恢复） */
    initialPage: Int,
    onPageChanged: (page: Int, total: Int) -> Unit,
    onRegisterKeyHandler: ((Int) -> Unit) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToggleToolbar: () -> Unit,
    /** 上一章正文：空闲时预分页，并把换章页画成它的最后一页 */
    prevParagraphs: List<String> = emptyList(),
    /** 下一章正文：空闲时预分页，并把换章页画成它的第一页 */
    nextParagraphs: List<String> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()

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

    // 分页结果按「章 + 版式」缓存。
    //
    // 一章要逐段测量几百次，在两章之间来回切时每次都重测，切一次就卡一下。
    // 版式（宽高、栏数、字体、字号、行高、段距、缩进、对齐）不变时结果可以复用，
    // 所以第二次起直接命中缓存；改了版式则键不同，自然重排。
    val pageCache = remember { mutableMapOf<String, List<NovelPage>>() }

    fun layoutKeyOf(index: Int): String =
        buildString {
            append(index).append('|')
            append(columnWidthPx).append('|')
            append(areaHeight).append('|')
            append(columns).append('|')
            append(typography.fontSize).append('|')
            append(typography.lineHeightPercent).append('|')
            append(typography.paragraphSpacing).append('|')
            append(typography.sidePadding).append('|')
            append(typography.firstLineIndent).append('|')
            append(typography.justify).append('|')
            append(typography.fontFamily?.hashCode() ?: 0)
        }

    fun paginateCached(
        index: Int,
        source: List<String>,
    ): List<NovelPage> {
        if (columnWidthPx <= 0 || areaHeight <= 0 || source.isEmpty()) return emptyList()
        return pageCache.getOrPut(layoutKeyOf(index)) {
            NovelPaginator
                .paginate(
                    measurer = measurer,
                    paragraphs = source,
                    style = textStyle,
                    // 比渲染宽度窄 1~2px：让测量结果只会「偏高」不会「偏矮」。
                    // 偏高的代价是栏底偶尔空一行，偏矮的代价是最后一行被切掉——后者不能接受。
                    columnWidthPx = (columnWidthPx - 2).coerceAtLeast(1),
                    columnHeightPx = areaHeight,
                    columns = columns,
                    paragraphSpacingPx = paragraphSpacingPx,
                    indent = typography.firstLineIndent,
                ).also {
                    // 只留最近几章：换版式后旧键失效，不清会一直涨
                    if (pageCache.size > PAGE_CACHE_LIMIT) {
                        pageCache.keys.take(pageCache.size - PAGE_CACHE_LIMIT).forEach(pageCache::remove)
                    }
                }
        }
    }

    val currentLayoutKey = layoutKeyOf(chapterIndex)
    val pages = remember(currentLayoutKey) { paginateCached(chapterIndex, paragraphs) }

    if (pages.isEmpty()) {
        // 探针：用与正文完全相同的内边距量出可用区，量到就重新分页
        Box(modifier = modifier.fillMaxSize().background(palette.background)) {
            PageContentArea(
                sidePadding = typography.sidePadding,
                onSizeChanged = { width, height ->
                    areaWidth = width
                    areaHeight = height
                },
            ) { }
        }
        return
    }

    // 相邻章节的预分页结果。
    //
    // 放在当前章画出来之后再做：一开始就排三章会让首屏明显变慢。
    // 排好之后换章页直接画相邻章的真实页面，翻过章界看到的就是正文，不再有过渡页。
    var prevPages by remember(currentLayoutKey) { mutableStateOf(emptyList<NovelPage>()) }
    var nextPages by remember(currentLayoutKey) { mutableStateOf(emptyList<NovelPage>()) }
    LaunchedEffect(currentLayoutKey, prevParagraphs, nextParagraphs) {
        delay(PREWARM_DELAY_MS)
        if (prevParagraphs.isNotEmpty() && prevPages.isEmpty()) {
            prevPages = paginateCached(chapterIndex - 1, prevParagraphs)
        }
        if (nextParagraphs.isNotEmpty() && nextPages.isEmpty()) {
            nextPages = paginateCached(chapterIndex + 1, nextParagraphs)
        }
    }

    // initialPage 为负表示「本章最后一页」：往回翻章时落在上一章末尾
    val startPage = if (initialPage < 0) pages.lastIndex else initialPage.coerceIn(0, pages.lastIndex)

    // 前后各挂一个"换章页"，滑动才能跨章。
    //
    // 只靠点击/音量键换章的话，滑到本章最后一页再往左滑是没有目标的——Pager 到边界就停住，
    // 手感上像"滑不动"。这里把第 0 页和最后一页留给相邻章节的页面，
    // 真正的内容页是 1..pages.size，页码对外仍然从 1 开始。
    val pageCount = pages.size + 2
    val pagerState: PagerState =
        rememberPagerState(
            initialPage = startPage + 1,
        ) { pageCount }

    // 换章后立刻把位置挪到内容页。
    //
    // 用 requestScrollToPage 而不是 scrollToPage：后者要等一次挂起调度，
    // 中间会先画出一帧换章页，来回切章时就是那一下闪烁。
    SideEffect {
        val target = startPage + 1
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.requestScrollToPage(target)
        }
    }

    // 重新分页后页数可能变少，把当前页夹回合法范围
    LaunchedEffect(pages.size) {
        if (pagerState.currentPage > pageCount - 1) {
            pagerState.scrollToPage(pageCount - 1)
        }
    }

    LaunchedEffect(pagerState, pages.size) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            // 只有落在内容页时才回报页码（换章页不参与进度）
            if (page in 1..pages.size) onPageChanged(page - 1, pages.size)
        }
    }

    // 滑到换章页并停稳 → 换章。
    // 用"停稳"而不是"当前页等于换章页"：翻页动画经过它时不能立刻换章。
    LaunchedEffect(pagerState, pageCount) {
        snapshotFlow { pagerState.currentPage to pagerState.isScrollInProgress }
            .collect { (page, scrolling) ->
                if (scrolling) return@collect
                when (page) {
                    0 -> onPrevChapter()
                    pageCount - 1 -> onNextChapter()
                }
            }
    }

    // 音量键：在**组合作用域**里驱动动画。
    //
    // 不能让 Activity 用自己的 lifecycleScope 调用：那里没有 MonotonicFrameClock，
    // animateScrollToPage 会抛 "A MonotonicFrameClock is not available in this
    // CoroutineContext"（实测音量键翻页必崩）。
    LaunchedEffect(pagerState, pageCount) {
        onRegisterKeyHandler { direction ->
            // 边界内就滑到换章页，换章交给"停稳"那个监听：
            // 这样音量键、点击、滑动三条路径的换章行为完全一致
            val target = (pagerState.currentPage + direction).coerceIn(0, pageCount - 1)
            if (target != pagerState.currentPage) {
                scope.launch { pagerState.animateScrollToPage(target) }
            }
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .pointerInput(pagerState, pageCount) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat()
                        val height = size.height.toFloat()
                        val inCenterColumn = offset.x > width / 3f && offset.x < width * 2f / 3f
                        val inCenterRow = offset.y > height / 3f && offset.y < height * 2f / 3f
                        if (inCenterColumn && inCenterRow) {
                            onToggleToolbar()
                            return@detectTapGestures
                        }
                        // 上下点按也翻页：竖屏单手时更容易够到
                        val dx = offset.x - width / 2f
                        val dy = offset.y - height / 2f
                        val forward = if (abs(dx) >= abs(dy)) dx > 0 else dy > 0
                        val target =
                            (pagerState.currentPage + if (forward) 1 else -1)
                                .coerceIn(0, pageCount - 1)
                        if (target != pagerState.currentPage) {
                            scope.launch { pagerState.animateScrollToPage(target) }
                        }
                    }
                },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { index ->
            when {
                // 第 0 页：上一章的最后一页（还没预分页好时给一句提示）
                index == 0 -> {
                    val page = prevPages.lastOrNull()
                    if (page != null) {
                        NovelPageView(page, typography, palette, textStyle, density)
                    } else {
                        ChapterTurnHint(uiString(UiR.string.base_action_previous_chapter), palette.text.copy(alpha = 0.4f))
                    }
                }
                // 最后一页：下一章的第一页
                index == pageCount - 1 -> {
                    val page = nextPages.firstOrNull()
                    if (page != null) {
                        NovelPageView(page, typography, palette, textStyle, density)
                    } else {
                        ChapterTurnHint(uiString(UiR.string.base_action_next_chapter), palette.text.copy(alpha = 0.4f))
                    }
                }
                else ->
                    NovelPageView(
                        page = pages[index - 1],
                        typography = typography,
                        palette = palette,
                        textStyle = textStyle,
                        density = density,
                        // 转屏/分屏后可用区会变，这里跟着更新才能重新分页
                        onAreaChanged = { width, height ->
                            areaWidth = width
                            areaHeight = height
                        },
                    )
            }
        }

        // 页码胶囊：逐页模式下比「已读百分比」更有用，压在右下角不挡正文
        Text(
            text =
                if (pagerState.currentPage in 1..pages.size) {
                    "${pagerState.currentPage} / ${pages.size}"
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
}

/** 渲染一页：若干栏并排，每栏按自己的真实高度裁剪。 */
@Composable
private fun NovelPageView(
    page: NovelPage,
    typography: NovelTypography,
    palette: NovelPalette,
    textStyle: TextStyle,
    density: Density,
    onAreaChanged: ((width: Int, height: Int) -> Unit)? = null,
) {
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
                        Text(
                            text = block.text,
                            style = textStyle.copy(color = palette.text),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    // 整段按它在整章里的位置摆放，超出本栏的部分由上层裁掉
                                    .offset {
                                        IntOffset(0, (block.top - column.top).roundToInt())
                                    },
                        )
                    }
                }
            }
        }
    }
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

/**
 * 相邻章还没预分页好时的占位提示。
 *
 * 正常情况下看不到：当前章画完后就会在空闲时把相邻章排好，换章页直接显示正文。
 */
@Composable
private fun ChapterTurnHint(
    text: String,
    color: Color,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

/** 分页结果缓存保留的章数：够覆盖"在两章之间来回切"，又不会无限增长 */
private const val PAGE_CACHE_LIMIT = 6

/** 预分页延迟：让当前章先画出来，避免首屏和预分页抢主线程 */
private const val PREWARM_DELAY_MS = 300L

/** 换章页上的兜底提示文字 栏间距：两栏之间要留够空白，否则会读成一段 */
private val COLUMN_GUTTER = 32.dp

/** 正文与状态栏/导航栏之间再留一点呼吸，避免第一行贴着系统栏 */
private val PAGE_EDGE_PADDING = 8.dp

/** 一栏至少要放得下这么多个汉字，否则分两栏只会让人读得更累 */
private const val MIN_COLUMN_CHARS = 25

/** 一栏太矮时不分栏：一屏只剩十来行，翻页比读还勤 */
private const val MIN_COLUMN_HEIGHT_DP = 480f

/** 宽高比不到这个值（竖屏、接近方形）不分栏 */
private const val MIN_SPREAD_ASPECT = 1.2f

/**
 * 逐页模式下每页分几栏。
 *
 * 三个条件同时满足才分两栏：屏幕够宽（宽高比 ≥ 1.2）、够高（单栏 ≥ 480dp）、
 * 且每栏还能放下 25 个汉字。否则一律单栏——分栏是为了减少翻页次数，
 * 不是为了把字挤成一条窄缝。
 */
internal fun novelColumnCount(
    dualColumn: Boolean,
    widthDp: Float,
    heightDp: Float,
    fontSize: Int,
): Int {
    if (!dualColumn) return 1
    if (heightDp < MIN_COLUMN_HEIGHT_DP) return 1
    if (widthDp < heightDp * MIN_SPREAD_ASPECT) return 1
    val minColumnWidth = fontSize * MIN_COLUMN_CHARS
    return if (widthDp >= minColumnWidth * 2 + COLUMN_GUTTER.value) 2 else 1
}
