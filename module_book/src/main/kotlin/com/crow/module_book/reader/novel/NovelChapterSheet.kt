@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import com.crow.base.R as baseR
import com.crow.module_book.R as bookR

private enum class ChapterScrollTarget {
    Top,
    Current,
    CurrentWithContext,
}

private data class ChapterScrollRequest(
    val id: Long,
    val target: ChapterScrollTarget,
)

private enum class SheetGlyph {
    Search,
    Sort,
    Locate,
    Top,
    Clear,
}

/**
 * 章节目录抽屉。
 *
 * 顶部显示当前卷标题，点击标题可在卷列表与章节列表之间切换，左右箭头直接翻到上一卷或下一卷；
 * 章节列表支持卷内标题/原始章号搜索、正倒序切换、定位当前章与回到顶部，
 * 所有筛选和排序都保留原始章号与原始下标，定位/回顶请求以最新一次为准。
 */
@Composable
fun NovelChapterSheet(
    visible: Boolean,
    chapters: List<String>,
    volumeNames: List<String>,
    volumeIndex: Int,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onVolumePick: (Int) -> Unit,
    onPick: (Int) -> Unit,
    chapterParagraphs: List<List<String>> = emptyList(),
    volumeId: String = "",
    loading: Boolean = false,
    onBodyHitPick: (String, NovelBodySearchHit) -> Unit = { _, _ -> },
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 固定面板含顶部手柄约占屏高六成：内容高度固定，结果多少不会让输入框上下跳动
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val handleHeight = dimensionResource(baseR.dimen.base_dp32)
    val panelHeight = ((screenHeight * 0.6f).dp - handleHeight).coerceAtLeast(0.dp)
    val chapterListState = rememberLazyListState()
    val volumeListState = rememberLazyListState()
    // 每次重新打开都回到章节列表，卷列表只在用户主动切换时出现
    var showVolumeList by remember { mutableStateOf(false) }

    val hasVolumes = volumeNames.isNotEmpty()
    val showingVolumes = showVolumeList && hasVolumes
    // 外部传入的卷下标可能越界，展示与滚动前先收敛到合法范围
    val safeVolumeIndex =
        if (hasVolumes) {
            volumeIndex.coerceIn(0, volumeNames.lastIndex)
        } else {
            0
        }
    // 搜索与待滚动状态按卷下标重建：实际换卷时自动清空过滤并收起搜索
    var query by remember(safeVolumeIndex) { mutableStateOf("") }
    var searchExpanded by remember(safeVolumeIndex) { mutableStateOf(false) }
    var searchScope by remember(safeVolumeIndex, volumeId) { mutableStateOf(NovelBodySearchScope.Chapters) }
    var pendingScroll by remember(safeVolumeIndex) { mutableStateOf<ChapterScrollRequest?>(null) }
    var descending by remember { mutableStateOf(false) }
    var scrollRequestId by remember { mutableStateOf(0L) }
    // 章节项只在 chapters 变化时构建一次，查询或排序变化只筛选现有条目
    val allEntries = remember(chapters) { NovelChapterListLogic.buildEntries(chapters) }
    val bodyModeActive = searchExpanded && searchScope == NovelBodySearchScope.Body
    // 筛选/排序只随依赖变化重算；正文搜索期间不按正文查询额外过滤章节目录
    val displayedEntries =
        remember(allEntries, query, descending, bodyModeActive) {
            if (bodyModeActive) {
                allEntries
            } else {
                NovelChapterListLogic.filterAndSort(allEntries, query, descending)
            }
        }
    val searchFocusRequester = remember { FocusRequester() }
    val requestChapterScroll: (ChapterScrollTarget) -> Unit = { target ->
        scrollRequestId += 1L
        pendingScroll = ChapterScrollRequest(scrollRequestId, target)
    }

    val canGoPrev = hasVolumes && safeVolumeIndex > 0
    val canGoNext = hasVolumes && safeVolumeIndex < volumeNames.lastIndex
    val fallbackTitle = stringResource(com.crow.base.R.string.base_action_contents)
    val volumeTitle =
        volumeNames.getOrNull(safeVolumeIndex)?.takeIf { it.isNotBlank() } ?: fallbackTitle
    val prevVolumeDescription = stringResource(bookR.string.book_previous_volume)
    val nextVolumeDescription = stringResource(bookR.string.book_next_volume)
    val transparent = Color.Transparent

    // 首次打开、切换卷列表或换卷后，按当前章把列表落在靠上的位置
    LaunchedEffect(visible, showingVolumes, safeVolumeIndex, currentIndex, chapters.size, volumeNames.size) {
        if (!visible) return@LaunchedEffect
        if (showingVolumes) {
            pendingScroll = null
            // 卷列表把当前卷放在靠上的位置，前后各露几行，便于相邻翻卷
            volumeListState.scrollToItem((safeVolumeIndex - 2).coerceAtLeast(0))
        } else {
            // 同样走请求队列：若随后用户点了定位/回顶，较新的请求会覆盖本次滚动
            requestChapterScroll(ChapterScrollTarget.CurrentWithContext)
        }
    }

    // 统一处理定位与回顶：等待新列表布局完成，再按最新请求滚动，旧请求自动失效
    LaunchedEffect(visible, showingVolumes, displayedEntries, pendingScroll, bodyModeActive) {
        if (!visible || showingVolumes) return@LaunchedEffect
        if (bodyModeActive) {
            // 正文搜索接管列表，丢弃目录待滚动请求，返回章节模式时不误跳
            if (pendingScroll != null) pendingScroll = null
            return@LaunchedEffect
        }
        val request = pendingScroll ?: return@LaunchedEffect
        val targetPosition =
            when (request.target) {
                ChapterScrollTarget.Top -> if (displayedEntries.isEmpty()) -1 else 0
                ChapterScrollTarget.Current -> NovelChapterListLogic.positionOf(displayedEntries, currentIndex)
                ChapterScrollTarget.CurrentWithContext -> {
                    val position = NovelChapterListLogic.positionOf(displayedEntries, currentIndex)
                    if (position >= 0) (position - 2).coerceAtLeast(0) else -1
                }
            }
        if (targetPosition !in displayedEntries.indices) {
            if (pendingScroll?.id == request.id) pendingScroll = null
            return@LaunchedEffect
        }
        withFrameNanos { }
        if (pendingScroll?.id != request.id) return@LaunchedEffect
        chapterListState.scrollToItem(targetPosition)
        if (pendingScroll?.id == request.id) pendingScroll = null
    }

    // 与设置页一致：不遮罩、固定约六成屏高，关掉之前也能看到正文
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        // 抽屉固定高度、只有顶部手柄能拖：内容区怎么滑都不会把面板顶上去
        dragHandle = {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(handleHeight),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(dimensionResource(baseR.dimen.base_dp32))
                            .height(dimensionResource(baseR.dimen.base_dp4))
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(dimensionResource(baseR.dimen.base_dp2_5)),
                            ),
                )
            }
        },
        scrimColor = transparent,
    ) {
        // 使用弹层自身的焦点域，避免清理焦点时影响宿主页面
        val focusManager = LocalFocusManager.current
        // 搜索框展开时自动聚焦，收起、隐藏或切到卷列表时释放焦点以隐藏键盘
        LaunchedEffect(searchExpanded, showingVolumes) {
            if (searchExpanded && !showingVolumes) {
                // 等待搜索框随本帧组合挂载后再请求焦点，避免请求丢失
                withFrameNanos { }
                searchFocusRequester.requestFocus()
            } else {
                focusManager.clearFocus()
            }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .height(panelHeight),
        ) {
            // 紧凑的当前卷标题栏：左右翻卷箭头夹住可切换的卷标题
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = dimensionResource(baseR.dimen.base_dp5),
                            end = dimensionResource(baseR.dimen.base_dp5),
                            bottom = dimensionResource(baseR.dimen.base_dp5),
                        ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VolumeArrowButton(
                    pointsLeft = true,
                    enabled = canGoPrev,
                    description = prevVolumeDescription,
                    onClick = {
                        if (canGoPrev) {
                            onVolumePick(safeVolumeIndex - 1)
                            showVolumeList = false
                        }
                    },
                )
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                            .clickable(
                                enabled = hasVolumes,
                                role = Role.Button,
                                onClick = { showVolumeList = !showVolumeList },
                            ).padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp5),
                                vertical = dimensionResource(baseR.dimen.base_dp10),
                            ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = volumeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(dimensionResource(baseR.dimen.base_dp4)))
                    ToggleChevronGlyph(
                        expanded = showingVolumes,
                        tint =
                            if (hasVolumes) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            },
                    )
                }
                VolumeArrowButton(
                    pointsLeft = false,
                    enabled = canGoNext,
                    description = nextVolumeDescription,
                    onClick = {
                        if (canGoNext) {
                            onVolumePick(safeVolumeIndex + 1)
                            showVolumeList = false
                        }
                    },
                )
            }
            if (showingVolumes) {
                LazyColumn(
                    state = volumeListState,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                ) {
                    itemsIndexed(volumeNames) { index, title ->
                        val selected = index == safeVolumeIndex
                        SheetRow(
                            title = title,
                            trailing = "${index + 1}",
                            selected = selected,
                            onClick = {
                                onVolumePick(index)
                                showVolumeList = false
                                onDismiss()
                            },
                        )
                    }
                }
            } else {
                ChapterToolbar(
                    query = query,
                    searchExpanded = searchExpanded,
                    searchScope = searchScope,
                    descending = descending,
                    searchFocusRequester = searchFocusRequester,
                    onQueryChange = { newQuery ->
                        if (newQuery != query) {
                            query = newQuery
                            // 搜索词变化后回到当前显示结果顶部；正文搜索不滚动章节列表
                            if (!bodyModeActive) {
                                requestChapterScroll(ChapterScrollTarget.Top)
                            }
                        }
                    },
                    onOpenSearch = { searchExpanded = true },
                    onScopeChange = { newScope ->
                        if (newScope != searchScope) {
                            searchScope = newScope
                            // 切到正文模式后目录列表不再显示，清掉遗留的目录滚动请求
                            if (newScope == NovelBodySearchScope.Body) {
                                pendingScroll = null
                            }
                        }
                    },
                    onTrailingClick = {
                        if (query.isNotEmpty()) {
                            query = ""
                            // 清除过滤后回到完整列表顶部；正文模式仅清空关键词
                            if (!bodyModeActive) {
                                requestChapterScroll(ChapterScrollTarget.Top)
                            }
                        } else {
                            searchExpanded = false
                            searchScope = NovelBodySearchScope.Chapters
                            focusManager.clearFocus()
                        }
                    },
                    onSortToggle = {
                        descending = !descending
                        // 正倒序切换后从新顺序的第一项开始看
                        requestChapterScroll(ChapterScrollTarget.Top)
                    },
                    onLocate = {
                        // 定位前清除会隐藏当前章的过滤并收起搜索，避免键盘遮挡
                        query = ""
                        searchExpanded = false
                        searchScope = NovelBodySearchScope.Chapters
                        focusManager.clearFocus()
                        val target =
                            if (currentIndex in chapters.indices) {
                                ChapterScrollTarget.Current
                            } else {
                                ChapterScrollTarget.Top
                            }
                        requestChapterScroll(target)
                    },
                    onTop = {
                        // 回到当前显示列表的顶部，保留现有筛选与排序
                        requestChapterScroll(ChapterScrollTarget.Top)
                    },
                )
                if (bodyModeActive) {
                    // 结果随查询、卷与正文内容变化立即失效，避免新查询下仍有一帧旧结果可点
                    var bodySearchResult by remember(
                        query,
                        volumeId,
                        chapters,
                        chapterParagraphs,
                        loading,
                    ) {
                        mutableStateOf<NovelBodySearchResult?>(null)
                    }
                    // 正文搜索只在正文面板实际展示时运行：离开分支即取消旧协程，
                    // 输入停顿约 250ms 后到后台线程查找，后台只读取捕获的不可变快照
                    LaunchedEffect(query, volumeId, chapters, chapterParagraphs, loading) {
                        if (loading || query.isBlank()) return@LaunchedEffect
                        val querySnapshot = query
                        delay(NOVEL_BODY_SEARCH_DEBOUNCE_MS)
                        val result =
                            withContext(Dispatchers.Default) {
                                val backgroundScope = this
                                searchNovelBody(
                                    chapterNames = chapters,
                                    chapterParagraphs = chapterParagraphs,
                                    query = querySnapshot,
                                    isActive = { backgroundScope.isActive },
                                )
                            }
                        bodySearchResult = result
                    }
                    // 搜索中由非空词、非加载且尚无结果推导，不保留冗余状态
                    val searching = query.isNotBlank() && !loading && bodySearchResult == null
                    NovelBodySearchContent(
                        query = query,
                        loading = loading,
                        searching = searching,
                        result = bodySearchResult,
                        onHitClick = { hit ->
                            focusManager.clearFocus()
                            onBodyHitPick(volumeId, hit)
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                    )
                } else if (displayedEntries.isNotEmpty()) {
                    LazyColumn(
                        state = chapterListState,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                    ) {
                        items(
                            items = displayedEntries,
                            key = { entry -> entry.originalIndex },
                        ) { entry ->
                            val selected = entry.originalIndex == currentIndex
                            SheetRow(
                                title = entry.title,
                                trailing = "${entry.displayNumber}",
                                selected = selected,
                                onClick = {
                                    focusManager.clearFocus()
                                    onPick(entry.originalIndex)
                                    onDismiss()
                                },
                            )
                        }
                    }
                } else {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(
                                    horizontal = dimensionResource(baseR.dimen.base_dp15),
                                    vertical = dimensionResource(baseR.dimen.base_dp15),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (query.isNotBlank()) {
                            Text(
                                text = stringResource(bookR.string.book_chapter_search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Box(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
        }
    }
}

@Composable
private fun ChapterToolbar(
    query: String,
    searchExpanded: Boolean,
    searchScope: NovelBodySearchScope,
    descending: Boolean,
    searchFocusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onScopeChange: (NovelBodySearchScope) -> Unit,
    onTrailingClick: () -> Unit,
    onSortToggle: () -> Unit,
    onLocate: () -> Unit,
    onTop: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val bodyMode = searchExpanded && searchScope == NovelBodySearchScope.Body
    val searchDescription = stringResource(bookR.string.book_chapter_search)
    val searchHint =
        stringResource(
            if (bodyMode) {
                bookR.string.book_body_search_hint
            } else {
                bookR.string.book_chapter_search_hint
            },
        )
    val clearDescription = stringResource(bookR.string.book_chapter_search_clear)
    val closeDescription = stringResource(bookR.string.book_chapter_search_close)
    val sortDescription =
        stringResource(
            if (descending) {
                bookR.string.book_chapter_sort_asc
            } else {
                bookR.string.book_chapter_sort_desc
            },
        )
    val locateDescription = stringResource(bookR.string.book_chapter_locate)
    val topDescription = stringResource(bookR.string.book_chapter_top)
    val trailingDescription = if (query.isNotEmpty()) clearDescription else closeDescription
    val trailingTint = MaterialTheme.colorScheme.onSurfaceVariant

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
            if (searchExpanded) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .focusRequester(searchFocusRequester),
                    singleLine = true,
                    textStyle =
                        MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    decorationBox = { innerTextField ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = searchHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                innerTextField()
                            }
                            Box(
                                modifier =
                                    Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                                        .clickable(role = Role.Button, onClick = onTrailingClick)
                                        .semantics { contentDescription = trailingDescription },
                                contentAlignment = Alignment.Center,
                            ) {
                                SheetGlyphCanvas(
                                    glyph = SheetGlyph.Clear,
                                    tint = trailingTint,
                                )
                            }
                        }
                    },
                )
            } else {
                SheetIconButton(
                    description = searchDescription,
                    glyph = SheetGlyph.Search,
                    onClick = onOpenSearch,
                )
                Spacer(Modifier.weight(1f))
            }
            // 正文模式隐藏仅作用于章节目录的排序、定位与回顶，避免误操作目录状态
            if (!bodyMode) {
                SheetIconButton(
                    description = sortDescription,
                    glyph = SheetGlyph.Sort,
                    active = descending,
                    onClick = onSortToggle,
                )
                SheetIconButton(
                    description = locateDescription,
                    glyph = SheetGlyph.Locate,
                    onClick = onLocate,
                )
                SheetIconButton(
                    description = topDescription,
                    glyph = SheetGlyph.Top,
                    onClick = onTop,
                )
            }
        }
        if (searchExpanded) {
            NovelBodySearchScopeToggle(
                scope = searchScope,
                onScopeChange = onScopeChange,
                modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp5)),
            )
        }
    }
}

@Composable
private fun SheetIconButton(
    description: String,
    glyph: SheetGlyph,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    val tint =
        if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        SheetGlyphCanvas(
            glyph = glyph,
            tint = tint,
            active = active,
        )
    }
}

@Composable
private fun SheetGlyphCanvas(
    glyph: SheetGlyph,
    tint: Color,
    active: Boolean = false,
) {
    Canvas(
        modifier =
            Modifier
                .width(dimensionResource(baseR.dimen.base_dp15))
                .height(dimensionResource(baseR.dimen.base_dp15)),
    ) {
        val stroke = size.width * 0.14f

        fun line(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            color: Color = tint,
        ) {
            drawLine(
                color,
                Offset(x1 * size.width, y1 * size.height),
                Offset(x2 * size.width, y2 * size.height),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        when (glyph) {
            SheetGlyph.Search -> {
                drawCircle(
                    color = tint,
                    radius = size.width * 0.29f,
                    center = Offset(size.width * 0.42f, size.height * 0.42f),
                    style = Stroke(width = stroke),
                )
                line(0.64f, 0.64f, 0.86f, 0.86f)
            }
            SheetGlyph.Sort -> {
                // 左侧上箭头代表正序、右侧下箭头代表倒序，当前生效的一侧高亮
                val upTint = if (active) tint.copy(alpha = 0.35f) else tint
                val downTint = if (active) tint else tint.copy(alpha = 0.35f)
                line(0.3f, 0.8f, 0.3f, 0.2f, upTint)
                line(0.3f, 0.2f, 0.14f, 0.4f, upTint)
                line(0.3f, 0.2f, 0.46f, 0.4f, upTint)
                line(0.7f, 0.2f, 0.7f, 0.8f, downTint)
                line(0.7f, 0.8f, 0.54f, 0.6f, downTint)
                line(0.7f, 0.8f, 0.86f, 0.6f, downTint)
            }
            SheetGlyph.Locate -> {
                drawCircle(
                    color = tint,
                    radius = size.width * 0.27f,
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    style = Stroke(width = stroke),
                )
                line(0.5f, 0.08f, 0.5f, 0.26f)
                line(0.5f, 0.74f, 0.5f, 0.92f)
                line(0.08f, 0.5f, 0.26f, 0.5f)
                line(0.74f, 0.5f, 0.92f, 0.5f)
            }
            SheetGlyph.Top -> {
                line(0.22f, 0.16f, 0.78f, 0.16f)
                line(0.5f, 0.86f, 0.5f, 0.34f)
                line(0.5f, 0.34f, 0.28f, 0.58f)
                line(0.5f, 0.34f, 0.72f, 0.58f)
            }
            SheetGlyph.Clear -> {
                line(0.24f, 0.24f, 0.76f, 0.76f)
                line(0.76f, 0.24f, 0.24f, 0.76f)
            }
        }
    }
}

@Composable
private fun SheetRow(
    title: String,
    trailing: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        Color.Transparent
                    },
                ).padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp15),
                    vertical = dimensionResource(baseR.dimen.base_dp12),
                ),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = dimensionResource(baseR.dimen.base_dp5)),
        )
    }
}

@Composable
private fun VolumeArrowButton(
    pointsLeft: Boolean,
    enabled: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val tint =
        if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .width(dimensionResource(baseR.dimen.base_dp15))
                    .height(dimensionResource(baseR.dimen.base_dp15)),
        ) {
            val stroke = size.width * 0.16f
            val left = size.width * 0.3f
            val right = size.width * 0.7f
            val top = size.height * 0.2f
            val bottom = size.height * 0.8f
            val midY = size.height * 0.5f
            if (pointsLeft) {
                drawLine(tint, Offset(right, top), Offset(left, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(right, bottom), Offset(left, midY), strokeWidth = stroke, cap = StrokeCap.Round)
            } else {
                drawLine(tint, Offset(left, top), Offset(right, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(left, bottom), Offset(right, midY), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ToggleChevronGlyph(
    expanded: Boolean,
    tint: Color,
) {
    // 收起时显示向下箭头提示可展开卷列表，展开后旋转为向上箭头提示可收起
    Canvas(
        modifier =
            Modifier
                .width(dimensionResource(baseR.dimen.base_dp15))
                .height(dimensionResource(baseR.dimen.base_dp15))
                .rotate(if (expanded) 180f else 0f),
    ) {
        val stroke = size.width * 0.15f
        val fromY = size.height * 0.36f
        val toY = size.height * 0.64f
        drawLine(tint, Offset(size.width * 0.22f, fromY), Offset(size.width * 0.5f, toY), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.5f, toY), Offset(size.width * 0.78f, fromY), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
