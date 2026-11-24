package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 逐页模式的正文区。
 *
 * 排版与切页交给 [NovelPaginator]，本组件只负责把某一页的块摆到正确位置并裁掉溢出，
 * 以及处理手势：点中间切工具栏，点左/右三分之一上一页/下一页，到头了换章；音量键同理。
 *
 * 两个关键点：
 * 1. **可用区域从渲染它的那个 Column 上量**，不要用外层尺寸再自己扣状态栏/内边距。
 *    外层尺寸和真实正文区之间隔着内边距与系统栏，估错一点就会少装好几行。
 * 2. **一页摆的是完整段落，不是切开的片段**，靠裁剪露出该页的部分。段落只排版一次，
 *    行距与段间距不会因为切片而重复计算，页底既不会空一大块，也不会切到半个字。
 */
@Composable
internal fun NovelPagedContent(
    paragraphs: List<String>,
    chapterIndex: Int,
    typography: NovelTypography,
    palette: NovelPalette,
    /** 进入本章时要落到的页（章内进度恢复） */
    initialPage: Int,
    onPageChanged: (page: Int, total: Int) -> Unit,
    onRegisterKeyHandler: ((Int) -> Unit) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToggleToolbar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()

    // 必须和 Text 实际使用的样式完全一致。
    //
    // Text 会把传入的 style 合并到 LocalTextStyle 上，主题里的字间距、字体特性
    // 等属性会跟着进来；只拿自己构造的样式去测量，测出来的行数和渲染出来的行数
    // 会有细微差别，累积到页底就是最后一行被切掉一半。
    val baseStyle = LocalTextStyle.current
    val textStyle = remember(typography, baseStyle) {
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

    // 正文可用区（已扣掉两侧留白与系统栏）：由渲染正文的那个 Column 量出来
    var areaWidth by remember { mutableIntStateOf(0) }
    var areaHeight by remember { mutableIntStateOf(0) }

    val pages = remember(
        paragraphs,
        chapterIndex,
        areaWidth,
        areaHeight,
        typography.fontFamily,
        typography.fontSize,
        typography.lineHeightPercent,
        typography.paragraphSpacing,
        typography.sidePadding,
        typography.firstLineIndent,
        typography.justify,
        paragraphSpacingPx,
    ) {
        if (areaWidth <= 0 || areaHeight <= 0) {
            emptyList()
        } else {
            NovelPaginator.paginate(
                measurer = measurer,
                paragraphs = paragraphs,
                style = textStyle,
                // 比渲染宽度窄 1~2px：让测量结果只会「偏高」不会「偏矮」。
                // 偏高的代价是页底偶尔空一行，偏矮的代价是最后一行被切掉——后者不能接受。
                widthPx = (areaWidth - 2).coerceAtLeast(1),
                pageHeightPx = areaHeight,
                paragraphSpacingPx = paragraphSpacingPx,
                indent = typography.firstLineIndent,
            )
        }
    }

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

    val pagerState: PagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, pages.lastIndex),
    ) { pages.size }

    // 换章才回到目标页。不能把 pages.size 也放进 key：改字号会重新分页，那样会跳回本章开头。
    LaunchedEffect(chapterIndex) {
        val target = initialPage.coerceIn(0, pages.lastIndex)
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
    }

    // 重新分页后页数可能变少，把当前页夹回合法范围
    LaunchedEffect(pages.size) {
        if (pagerState.currentPage > pages.lastIndex) {
            pagerState.scrollToPage(pages.lastIndex)
        }
    }

    LaunchedEffect(pagerState, pages.size) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            onPageChanged(page, pages.size)
        }
    }

    // 音量键：在**组合作用域**里驱动动画。
    //
    // 不能让 Activity 用自己的 lifecycleScope 调用：那里没有 MonotonicFrameClock，
    // animateScrollToPage 会抛 "A MonotonicFrameClock is not available in this
    // CoroutineContext"（实测音量键翻页必崩）。
    LaunchedEffect(pagerState, pages.size) {
        onRegisterKeyHandler { direction ->
            val target = pagerState.currentPage + direction
            when {
                target < 0 -> onPrevChapter()
                target > pages.lastIndex -> onNextChapter()
                else -> scope.launch { pagerState.animateScrollToPage(target) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(pagerState, pages.size) {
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
                    scope.launch {
                        val target = pagerState.currentPage + if (forward) 1 else -1
                        when {
                            target < 0 -> onPrevChapter()
                            target > pages.lastIndex -> onNextChapter()
                            else -> pagerState.animateScrollToPage(target)
                        }
                    }
                }
            },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { index ->
            val page = pages[index]
            PageContentArea(
                sidePadding = typography.sidePadding,
                // 转屏/分屏后可用区会变，这里跟着更新才能重新分页
                onSizeChanged = { width, height ->
                    areaWidth = width
                    areaHeight = height
                },
            ) {
                // 页高 = 下一页页顶 − 本页页顶，裁到这一高度。
                //
                // 之前裁的是整个可用区：当本页最后一个切页点早于一屏高度时，
                // 页面下方还空着一截，那一截会把下一页的第一行露出来并被裁掉半行，
                // 于是同一行在本页（半截）和下一页（完整）各出现一次。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { page.height.toDp() })
                        .clipToBounds(),
                ) {
                    page.blocks.forEach { block ->
                        Text(
                            text = block.text,
                            style = textStyle.copy(color = palette.text),
                            modifier = Modifier
                                .fillMaxWidth()
                                // 整段按它在整章里的位置摆放，超出本页的部分由上层裁掉
                                .offset {
                                    IntOffset(0, (block.top - page.top).roundToInt())
                                },
                        )
                    }
                }
            }
        }

        // 页码胶囊：逐页模式下比「已读百分比」更有用，压在右下角不挡正文
        Text(
            text = "${pagerState.currentPage + 1} / ${pages.size}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = palette.text.copy(alpha = 0.5f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 12.dp,
                    bottom = with(density) {
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    } + 6.dp,
                ),
        )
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
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = sidePadding.dp,
                end = sidePadding.dp,
                top = statusBar + PAGE_EDGE_PADDING,
                bottom = navBar + PAGE_EDGE_PADDING,
            )
            .then(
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

/** 正文与状态栏/导航栏之间再留一点呼吸，避免第一行贴着系统栏 */
private val PAGE_EDGE_PADDING = 8.dp
