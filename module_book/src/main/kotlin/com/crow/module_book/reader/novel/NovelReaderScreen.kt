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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
    onOpenChapters: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleNight: () -> Unit,
    onViewportHeightChanged: (Int) -> Unit,
    /** 把实际使用的翻页像素距离交给 Activity（音量键要用同一份） */
    onScrollDistanceChanged: (Float) -> Unit,
    onScrollSettled: (itemIndex: Int, offset: Int) -> Unit,
    /** 待恢复的章内位置；非空时由本组件消费并回调整清 */
    restore: NovelRestore? = null,
    onRestoreConsumed: () -> Unit = {},
    /** 逐页模式：正文走 HorizontalPager，滚动模式走 LazyColumn */
    paged: Boolean = false,
    /** 逐页模式下进入本章要落到的页 */
    initialPage: Int = 0,
    /** 逐页模式下是否允许分两栏（宽屏才真正生效） */
    dualColumn: Boolean = true,
    /** 相邻章正文：逐页模式用它空闲预分页，并把换章页画成相邻章的真实页面 */
    prevParagraphs: List<String> = emptyList(),
    nextParagraphs: List<String> = emptyList(),
    onPageChanged: (page: Int, total: Int) -> Unit = { _, _ -> },
    /** 逐页模式把「翻一页」注册回 Activity（音量键复用同一条路径） */
    onRegisterKeyHandler: ((Int) -> Unit) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var toolbarVisible by remember { mutableStateOf(true) }
    // 逐页模式的页码：副标题要显示「第 n / m 页」，与滚动模式的百分比区分
    var pagedPage by remember { mutableIntStateOf(0) }
    var pagedTotal by remember { mutableIntStateOf(0) }
    var viewportHeight by remember { mutableIntStateOf(0) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    // 翻页要滚动动画，而 detectTapGestures 的 onTap 不是挂起函数，所以借一个作用域
    val scope = rememberCoroutineScope()
    // 翻页距离：0 走整屏（留 10% 重叠，读起来有连续性），否则按「行 × 行高」
    val density = LocalDensity.current
    val scrollDistance =
        remember(viewportHeight, pageLines, typography.lineHeightSp, density) {
            if (pageLines <= 0) {
                viewportHeight * 0.9f
            } else {
                with(density) { (typography.lineHeightSp * pageLines).sp.toPx() }
            }
        }
    LaunchedEffect(scrollDistance) { onScrollDistanceChanged(scrollDistance) }

    // 换章时定位：有章内进度就恢复到那一段，否则回到段首。
    //
    // 这两件事必须在**同一个** effect 里做。之前 Activity 侧另有一个「恢复位置」的
    // effect，而本组件这里无条件 scrollToItem(0)：两个 effect 在同一次重组里跑，
    // 后者把前者刚恢复的位置又推回段首，表现就是"只记住了章、没记住位置"。
    LaunchedEffect(chapterIndex, chapterTitle) {
        val pending = restore
        if (pending != null) {
            // 负索引表示「本章末尾」：往回翻章时落在上一章结尾，而不是它的开头
            if (pending.paragraphIndex < 0) {
                listState.scrollToItem(paragraphs.lastIndex.coerceAtLeast(0))
            } else {
                listState.scrollToItem(pending.paragraphIndex, pending.offset)
            }
            onRestoreConsumed()
        } else {
            listState.scrollToItem(0, 0)
        }
    }

    // 滚动停下时把位置交给上层落盘（章内进度记忆）
    // 逐页模式下 listState 永远不动，但首帧仍会发出一次"未在滚动"，
    // 那会把滚动模式的进度写成 0 并覆盖掉逐页进度，所以这里要按模式隔开
    LaunchedEffect(listState, paged) {
        if (paged) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) {
                onScrollSettled(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            }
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
                prevParagraphs = prevParagraphs,
                nextParagraphs = nextParagraphs,
                onPageChanged = { page, total ->
                    pagedPage = page
                    pagedTotal = total
                    onPageChanged(page, total)
                },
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
                        Text(
                            text = chapterTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                            if (chapterCount > 0) {
                                Text(
                                    text = uiString(UiR.string.base_ui_reading_chapter, chapterIndex + 1, chapterCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Text(
                                text =
                                    if (paged && pagedTotal > 0) {
                                        uiString(UiR.string.base_ui_reading_page, pagedPage + 1, pagedTotal)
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
                        TextButton(onClick = onPrevChapter, enabled = chapterIndex > 0) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                            )
                            Text(
                                text =
                                    androidx.compose.ui.res
                                        .stringResource(com.crow.base.R.string.base_action_previous_chapter),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TextButton(onClick = onNextChapter, enabled = chapterIndex < chapterCount - 1) {
                            Text(
                                text =
                                    androidx.compose.ui.res
                                        .stringResource(com.crow.base.R.string.base_action_next_chapter),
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
