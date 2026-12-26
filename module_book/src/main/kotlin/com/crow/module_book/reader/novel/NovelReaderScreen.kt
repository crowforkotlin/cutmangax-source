package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 小说阅读界面。
 *
 * 正文用 [LazyColumn] 一段一个 item，而不是整章拼成一个字符串：
 * 字号/行距变化后 `LazyListState` 会保留「第一段可见的是哪一段 + 段内偏移」，
 * 于是改设置时阅读位置天然保持，不需要写任何「记录锚点再恢复」的代码。
 * 整章一个 Text 的写法做不到这点——总高度一变，滚动像素指向的文字就变了。
 *
 * 点击分区：左右各 1/3 翻页（按视口高度滚一屏），中间 1/3 切换工具栏。
 */
@Composable
fun NovelReaderScreen(
    bookName: String,
    chapterTitle: String,
    chapterIndex: Int,
    chapterCount: Int,
    paragraphs: List<String>,
    loading: Boolean,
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
    /** 按章节下标取正文列表引用：逐页模式用它后台预分页与跨章滚动窗口，越界返回空列表 */
    paragraphsFor: (Int) -> List<String> = { index ->
        if (index == chapterIndex) paragraphs else emptyList()
    },
    /** 逐页模式相邻章标题查询：由 Activity 按章节下标读取，避免复制章节列表 */
    chapterTitleFor: (Int) -> String = { chapterTitle },
    /** 逐页模式把「翻一页」注册回 Activity（音量键复用同一条路径） */
    onRegisterKeyHandler: ((Int) -> Unit) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var toolbarVisible by remember { mutableStateOf(true) }
    // 逐页显示状态由正文组件写入，顶栏只读取自己关心的那一小块
    val pagedDisplayState = remember(paged) { NovelPagedDisplayState() }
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
    LaunchedEffect(scrollDistance) { onScrollDistanceChanged(scrollDistance) }

    // 滚动模式的统一位置：章 + 段 + 原始段落字符偏移。
    // 行布局结果从实际渲染的 Text 回调收集，长段落也能按真实行顶换算字符位置。
    val sidePaddingPx = with(density) { typography.sidePadding.dp.toPx() }
    val scrollContentWidthPx = (viewportWidth - sidePaddingPx * 2f).toInt().coerceAtLeast(1)
    val scrollContentKey = remember(paragraphs) { novelContentKey(paragraphs) }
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
        listState.scrollToItem(target.itemIndex, target.offsetPx)
        // 等一帧，让 LazyColumn 真正应用新的滚动位置后再放开落盘
        withFrameNanos { }
        val pendingLocation = pending?.location?.takeIf { it.chapterIndex == chapterIndex }
        val anchor = pendingLocation ?: target.location
        scrollBinding =
            NovelScrollBinding(
                chapterIndex = chapterIndex,
                layoutKey = scrollLayoutKey,
                contentKey = scrollContentKey,
                paragraphIndex = target.location.paragraphIndex,
                charOffset = target.location.charOffset,
            )
        scrollAnchor = anchor
        val sig =
            "$scrollLayoutKey|$scrollContentKey|$chapterIndex|${target.location.paragraphIndex}|" +
                "${target.location.charOffset}|${target.itemIndex}|${target.offsetPx}"
        scrollSettleGate.reset()
        if (pending != null) latestOnRestoreConsumed()
        scrollRestoring = false
        if (scrollSettleGate.shouldEmit(sig)) {
            latestOnPositionSettled(
                NovelSettledPosition(
                    location = target.location,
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
            if (scrolling) return@collect
            if (paged || scrollRestoring) return@collect
            if (paragraphs.isEmpty()) return@collect
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return@collect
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
            if (!scrollSettleGate.shouldEmit(sig)) return@collect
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
    }

    // 已读百分比。
    //
    // 不能用「第一段可见」算：一屏能放下好几段，滑到底时第一段可见的仍然离末尾很远，
    // 于是永远到不了 100%。这里改成两段判断：
    //  - 还能往下滑 → 用「最后一段可见」的序号估算；
    //  - 已经滑不动（canScrollForward 为 false）→ 直接 100%。
    val percent by remember(paragraphs.size) {
        derivedStateOf {
            when {
                paragraphs.isEmpty() -> 0
                !listState.canScrollForward -> 100
                else -> {
                    val lastVisible =
                        listState.layoutInfo.visibleItemsInfo
                            .lastOrNull()
                            ?.index ?: 0
                    ((lastVisible + 1) * 100 / paragraphs.size).coerceIn(0, 100)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        // 背景图：固定不动（放在滚动容器外层），上面压一层可调遮罩保证文字可读
        if (palette.imageUri.isNotEmpty()) {
            // 新值是自己拷进私有目录的绝对路径；旧值可能是 content:// 或 file://，
            // 三种都交给 Coil，不要在这里按前缀分支处理
            val model: Any =
                remember(palette.imageUri) {
                    if (palette.imageUri.contains("://")) palette.imageUri else java.io.File(palette.imageUri)
                }
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (palette.imageDim > 0) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = palette.imageDim / 100f)),
                )
            }
        }

        // 逐页模式：正文交给 HorizontalPager；滚动模式仍是下面这个 LazyColumn。
        // 两条路径共用背景、工具栏与设置页，只换正文容器。
        if (paged) {
            NovelPagedContent(
                paragraphs = paragraphs,
                chapterIndex = chapterIndex,
                typography = typography,
                palette = palette,
                initialPage = initialPage,
                dualColumn = dualColumn,
                restore = restore,
                onRestoreConsumed = onRestoreConsumed,
                paragraphsFor = paragraphsFor,
                displayState = pagedDisplayState,
                onPositionSettled = onPositionSettled,
                onRegisterKeyHandler = onRegisterKeyHandler,
                onPrevChapter = onPrevChapter,
                onNextChapter = onNextChapter,
                onToggleToolbar = { toolbarVisible = !toolbarVisible },
                modifier = Modifier.fillMaxSize(),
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
                        // 点击分区。LazyColumn 只消费拖动、不消费点击，所以这个外层手势能拿到单击事件。
                        // scrollDistance 必须进 key：pointerInput 的块只在 key 变化时重建，
                        // 漏了它的话，改完翻页距离后点击仍在用旧的捕获值。
                        .pointerInput(tapToPage, viewportHeight, viewportWidth, scrollDistance) {
                            detectTapGestures { offset ->
                                val width = viewportWidth.toFloat()
                                val height = viewportHeight.toFloat()
                                val inCenterColumn = offset.x > width / 3f && offset.x < width * 2f / 3f
                                val inCenterRow = offset.y > height / 3f && offset.y < height * 2f / 3f
                                when {
                                    !tapToPage || (inCenterColumn && inCenterRow) ->
                                        toolbarVisible = !toolbarVisible
                                    else -> {
                                        // 九宫格里除中心格外，按「离中心更远的那条轴」决定方向：
                                        // 左右大半屏 → 左右翻页，上下大半屏 → 上下翻页，
                                        // 四个角按各自占优的轴走，不会出现点了没反应的位置。
                                        val dx = offset.x - width / 2f
                                        val dy = offset.y - height / 2f
                                        val forward =
                                            if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
                                                dx > 0
                                            } else {
                                                dy > 0
                                            }
                                        scope.launch {
                                            listState.animateScrollBy((if (forward) 1 else -1) * scrollDistance)
                                        }
                                    }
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
                    Text(
                        text = if (typography.firstLineIndent) "\u3000\u3000$paragraph" else paragraph,
                        style =
                            TextStyle(
                                fontFamily = typography.fontFamily,
                                fontSize = typography.fontSize.sp,
                                lineHeight = typography.lineHeightSp.sp,
                                color = palette.text,
                                textAlign = if (typography.justify) TextAlign.Justify else TextAlign.Start,
                            ),
                        modifier = Modifier.padding(bottom = typography.paragraphSpacing.dp),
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
        if (toolbarVisible) {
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
                        NovelTopBarTitle(
                            chapterTitle = chapterTitle,
                            paged = paged,
                            pagedDisplay = pagedDisplayState,
                            chapterTitleFor = chapterTitleFor,
                        )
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
                            NovelTopBarChapter(
                                chapterIndex = chapterIndex,
                                chapterCount = chapterCount,
                                paged = paged,
                                pagedDisplay = pagedDisplayState,
                            )
                            NovelTopBarPage(
                                paged = paged,
                                pagedDisplay = pagedDisplayState,
                                percent = percent,
                            )
                        }
                    }
                }
            }
        }

        // ===== 底部工具栏：上一章 / 下一章 + 目录 / 夜间 / 设置 =====
        if (toolbarVisible) {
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
                            .windowInsetsPadding(WindowInsets.navigationBars),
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
                        )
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
                        )
                        ReaderBarAction(
                            icon = { tint -> Icon(Icons.Filled.Settings, null, tint = tint) },
                            label = uiString(UiR.string.base_action_settings),
                            onClick = onOpenSettings,
                        )
                    }
                }
            }
        }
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
    percent: Int,
) {
    val entry = if (paged) pagedDisplay.entry else null
    Text(
        text =
            if (entry != null) {
                uiString(UiR.string.base_ui_reading_page, entry.pageIndex + 1, entry.pageCount)
            } else {
                uiString(UiR.string.base_ui_percentage, percent)
            },
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        softWrap = false,
    )
}

/** 底部工具栏的一个动作：图标在上、文字在下，三个入口等宽排布。 */
@Composable
private fun ReaderBarAction(
    icon: @Composable (Color) -> Unit,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(vertical = dimensionResource(baseR.dimen.base_dp2_5)),
    ) {
        IconButton(onClick = onClick) {
            icon(MaterialTheme.colorScheme.onSurface)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
