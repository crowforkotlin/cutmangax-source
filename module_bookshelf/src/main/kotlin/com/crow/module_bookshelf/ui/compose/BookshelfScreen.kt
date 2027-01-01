package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.ui.compose.BrowseMessage
import com.crow.mangax.ui.compose.DetailDisplayActions
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.TabSlidePager
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_bookshelf.R
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/** 书架排序字段：收藏时间 / 更新时间 / 阅读时间 */
enum class BookshelfSort(
    val field: String,
) {
    ADDED("datetime_modifier"),
    UPDATED("datetime_updated"),
    READ("datetime_browse"),
    ;

    fun order(ascending: Boolean): String = if (ascending) field else "-$field"
}

private val bookshelfSortOptions =
    listOf(BookshelfSort.UPDATED, BookshelfSort.ADDED, BookshelfSort.READ)

// FilterChip 容器左右内边距合计约 32dp，用实测标签宽度加上内边距判断是否放得下三个选项
private const val BOOKSHELF_SORT_CHIP_HORIZONTAL_PADDING_DP = 32f

/**
 * 按实际可用宽度与当前字体比例下的标签宽度判断宽屏排序胶囊是否放得下。
 * 宽度单位均为 dp，避免用固定屏幕宽度断点漏掉长翻译或大字号。
 */
internal fun bookshelfSortChipsFit(
    availableWidthDp: Float,
    prefixWidthDp: Float,
    chipLabelWidthsDp: List<Float>,
    spacingDp: Float,
    chipHorizontalPaddingDp: Float,
): Boolean {
    if (chipLabelWidthsDp.isEmpty()) return true
    val chipsWidthDp =
        chipLabelWidthsDp.fold(0f) { total, labelWidthDp ->
            total + labelWidthDp + chipHorizontalPaddingDp
        }
    val requiredWidthDp = prefixWidthDp + chipsWidthDp + spacingDp * chipLabelWidthsDp.size
    return requiredWidthDp <= availableWidthDp
}

/**
 * 书架页外壳。
 *
 * 版式与浏览页一致：顶栏（标题「书架」+ 右侧搜索）、漫画/小说左右标签页、
 * 下面一行左侧按可用宽度展示三个排序胶囊或当前排序紧凑下拉，右侧固定升降序与漏斗筛选按钮。
 *
 * 两个标签页都常驻组合（与浏览页同一个做法）：切换只做横向平移，
 * 各自的分页数据、滚动位置都原样保留。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    tabIndex: Int,
    onTabSelect: (Int) -> Unit,
    sort: BookshelfSort,
    ascending: Boolean,
    onSortSelect: (BookshelfSort) -> Unit,
    onToggleDirection: () -> Unit,
    filter: BookshelfFilter = BookshelfFilter.ALL,
    onFilterSelect: (BookshelfFilter) -> Unit = {},
    groupButton: @Composable () -> Unit = {},
    groupLabel: @Composable () -> Unit = {},
    selectionBar: (@Composable () -> Unit)? = null,
    isComicTab: Boolean,
    /** 是否已登录：未登录时不显示"未收藏 / 加载失败"，只提示登录 */
    isLoggedIn: Boolean = true,
    isEmpty: Boolean,
    isError: Boolean,
    onRetry: () -> Unit,
    onSearch: () -> Unit,
    /** 顶栏右侧与主页同款的头像按钮（未登录显示"登录"文字），暂时仍用来呼出侧滑栏 */
    avatar: android.graphics.drawable.Drawable? = null,
    onAvatarClick: () -> Unit = {},
    /** 未登录时头像左边的uiString(UiR.string.base_action_settings)入口，登录后不显示 */
    onOpenSettings: () -> Unit = {},
    onOpenDownload: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    recent: @Composable () -> Unit = {},
    comicContent: @Composable () -> Unit,
    novelContent: @Composable () -> Unit,
    onTagFilter: (() -> Unit)? = null,
    tagFiltered: Boolean = false,
    tagReadFailed: Boolean = false,
    snackbarHostState: SnackbarHostState? = null,
) {
    // 横滑挂到根 Column：续读卡、排序与标签等非列表区域起滑也先由本页识别；
    // 列表消费横滑/竖滚时退出，首尾向外滑不消费，才交给外层主页。
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .tabSwipe(
                    tabCount = 2,
                    selectedIndex = tabIndex,
                    onTabSelect = onTabSelect,
                ),
    ) {
        if (selectionBar != null) {
            selectionBar()
        } else {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.bookshelf_name),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                actions = {
                    // 下载与历史放在最左：这两个入口原本只在侧滑栏里，看书时伸手最远
                    IconButton(onClick = onOpenDownload) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = stringResource(R.string.bookshelf_download),
                        )
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = stringResource(R.string.bookshelf_history),
                        )
                    }
                    // 未登录才给设置入口（与主页一致）；登录后收起，头像直接贴右边
                    if (!isLoggedIn) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.bookshelf_name),
                            )
                        }
                    }
                    // 与主页顶栏同款：有头像就铺满按钮，未登录显示 primary 色的「登录」
                    IconButton(onClick = onAvatarClick) {
                        if (!isLoggedIn) {
                            Text(
                                text = stringResource(R.string.bookshelf_login),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        } else if (avatar == null) {
                            // 已登录但头像还没下载好：先用应用图标当默认头像（与关于页同一个图）
                            androidx.compose.foundation.Image(
                                painter =
                                    androidx.compose.ui.res
                                        .painterResource(com.crow.mangax.R.drawable.base_icon_app),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape),
                            )
                        } else {
                            AndroidView(
                                factory = { ctx -> android.widget.ImageView(ctx) },
                                update = { view ->
                                    view.setImageDrawable(avatar)
                                    view.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                                },
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .clip(androidx.compose.foundation.shape.CircleShape),
                            )
                        }
                    }
                },
                colors = MangaXThemeDefaults.topAppBarColors(),
                // 状态栏内边距由外壳统一给，这里再吃一次会把标题顶下去一整条
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(
                selected = tabIndex == 0,
                onClick = { onTabSelect(0) },
                text = { Text(stringResource(R.string.bookshelf_comic), fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { onTabSelect(1) },
                text = { Text(stringResource(R.string.bookshelf_novel), fontWeight = FontWeight.Bold) },
            )
        }

        if (selectionBar == null) {
            recent()

            // 窄屏和大字号将筛选移到下一行，排序文字与各操作保留独立点击区。
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = dimensionResource(baseR.dimen.base_dp10),
                        top = dimensionResource(baseR.dimen.base_dp2_5),
                        end = dimensionResource(baseR.dimen.base_dp10),
                    ),
            ) {
                val stackFilters = isLoggedIn && maxWidth < 480.dp * maxOf(1f, LocalDensity.current.fontScale / 1.2f)
                val spacing = dimensionResource(baseR.dimen.base_dp5)
                val filterActions: @Composable () -> Unit = {
                    if (isLoggedIn) {
                        BookshelfFilterSelector(
                            selectedFilter = filter,
                            onSelect = onFilterSelect,
                            onTagFilter = onTagFilter,
                            tagFiltered = tagFiltered,
                            tagReadFailed = tagReadFailed,
                        )
                        groupButton()
                    }
                }
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BookshelfSortSelector(
                            selectedSort = sort,
                            onSelect = onSortSelect,
                            modifier = Modifier.weight(1f),
                        )
                        if (!stackFilters) filterActions()
                        val grid = WorkView.Bookshelf.grid
                        DetailDisplayActions(
                            descending = !ascending,
                            grid = grid,
                            onToggleSort = onToggleDirection,
                            onToggleGrid = { WorkView.Bookshelf.saveGrid(!grid) },
                        )
                    }
                    if (stackFilters) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            filterActions()
                        }
                    }
                }
            }
            if (isLoggedIn) groupLabel()
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clipToBounds(),
        ) {
            // 漫画/小说两页始终常驻，交给共享容器做整宽相邻推移与 RTL 镜像
            TabSlidePager(
                selectedIndex = tabIndex,
                mountedIndices = listOf(0, 1),
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                if (index == 0) comicContent() else novelContent()
            }
            // 空态与错误态叠在列表上，而不是替换列表：两个列表都要留在视图树里，
            // 否则切回漫画 / 小说时滚动位置和分页数据都会丢。
            // 三者互斥：未登录 > 加载失败 > 未收藏，否则登录状态刚变化时两段文字会叠在一起。
            if (!isLoggedIn) {
                Box(modifier = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())) {
                    BrowseMessage(icon = Icons.Outlined.Lock, message = stringResource(R.string.bookshelf_need_login))
                }
            } else if (isError) {
                Box(modifier = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())) {
                    BrowseMessage(
                        icon = Icons.Outlined.Warning,
                        message = stringResource(mangaR.string.mangax_loading_error),
                        onRetry = onRetry,
                    )
                }
            } else if (isEmpty) {
                Box(modifier = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())) {
                    BrowseMessage(
                        icon = Icons.Outlined.Search,
                        message = stringResource(if (isComicTab) R.string.bookshelf_empty_comic else R.string.bookshelf_empty_novel),
                    )
                }
            }
            if (snackbarHostState != null) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BookshelfSortSelector(
    selectedSort: BookshelfSort,
    onSelect: (BookshelfSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sortTitle = stringResource(R.string.bookshelf_sort)
    val spacing = dimensionResource(baseR.dimen.base_dp5)
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val prefixStyle = MaterialTheme.typography.labelMedium
    val updatedLabel = stringResource(BookshelfSort.UPDATED.labelRes())
    val addedLabel = stringResource(BookshelfSort.ADDED.labelRes())
    val readLabel = stringResource(BookshelfSort.READ.labelRes())
    val chipLabels =
        remember(updatedLabel, addedLabel, readLabel) {
            listOf(updatedLabel, addedLabel, readLabel)
        }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        // 直接按当前字体比例测量文本宽度，再换算为 dp 与左侧实际可用宽度比较
        val prefixWidthDp =
            remember(sortTitle, prefixStyle, density, textMeasurer) {
                with(density) {
                    val layoutResult =
                        textMeasurer.measure(
                            text = AnnotatedString(sortTitle),
                            style = prefixStyle,
                            maxLines = 1,
                            softWrap = false,
                            density = density,
                        )
                    layoutResult.size.width
                        .toDp()
                        .value
                }
            }
        val chipLabelWidthsDp =
            remember(chipLabels, labelStyle, density, textMeasurer) {
                chipLabels.map { label ->
                    with(density) {
                        val layoutResult =
                            textMeasurer.measure(
                                text = AnnotatedString(label),
                                style = labelStyle,
                                maxLines = 1,
                                softWrap = false,
                                density = density,
                            )
                        layoutResult.size.width
                            .toDp()
                            .value
                    }
                }
            }
        val usesChipRow =
            bookshelfSortChipsFit(
                availableWidthDp = maxWidth.value,
                prefixWidthDp = prefixWidthDp,
                chipLabelWidthsDp = chipLabelWidthsDp,
                spacingDp = spacing.value,
                chipHorizontalPaddingDp = BOOKSHELF_SORT_CHIP_HORIZONTAL_PADDING_DP,
            )
        if (usesChipRow) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                Text(
                    text = sortTitle,
                    style = prefixStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                bookshelfSortOptions.forEach { field ->
                    BookshelfSortField(
                        selected = selectedSort,
                        field = field,
                        labelRes = field.labelRes(),
                        onSelect = onSelect,
                    )
                }
            }
        } else {
            BookshelfSortCompactSelector(
                selectedSort = selectedSort,
                sortTitle = sortTitle,
                onSelect = onSelect,
            )
        }
    }
}

@Composable
private fun BookshelfSortField(
    selected: BookshelfSort,
    field: BookshelfSort,
    labelRes: Int,
    onSelect: (BookshelfSort) -> Unit,
) {
    FilterChip(
        selected = selected == field,
        onClick = { if (selected != field) onSelect(field) },
        label = {
            Text(
                text = stringResource(labelRes),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun BookshelfSortCompactSelector(
    selectedSort: BookshelfSort,
    sortTitle: String,
    onSelect: (BookshelfSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = stringResource(selectedSort.labelRes())
    val description = "$sortTitle：$selectedLabel"
    Box {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(role = Role.Button, onClick = { expanded = true })
                    .semantics { contentDescription = description }
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(4.dp))
            DropdownArrowGlyph(tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            bookshelfSortOptions.forEach { option ->
                val isSelected = option == selectedSort
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = isSelected },
                    text = {
                        Text(
                            text = stringResource(option.labelRes()),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        expanded = false
                        if (option != selectedSort) onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun DropdownArrowGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = 1.8.dp.toPx()
        drawLine(
            color = tint,
            start = Offset(size.width * 0.22f, size.height * 0.36f),
            end = Offset(size.width * 0.5f, size.height * 0.64f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.5f, size.height * 0.64f),
            end = Offset(size.width * 0.78f, size.height * 0.36f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun BookshelfFilterSelector(
    selectedFilter: BookshelfFilter,
    onSelect: (BookshelfFilter) -> Unit,
    onTagFilter: (() -> Unit)?,
    tagFiltered: Boolean,
    tagReadFailed: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = stringResource(selectedFilter.labelRes())
    val description = stringResource(R.string.bookshelf_filter_button, selectedLabel)
    val isFiltered = selectedFilter != BookshelfFilter.ALL || tagFiltered
    val containerColor =
        if (isFiltered) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        }
    val iconTint =
        if (isFiltered) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Box {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerColor)
                    .clickable(role = Role.Button, onClick = { expanded = true })
                    .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            BookshelfFilterGlyph(tint = iconTint)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BookshelfFilter.values().forEach { option ->
                val isSelected = option == selectedFilter
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = isSelected },
                    text = {
                        Text(
                            text = stringResource(option.labelRes()),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        expanded = false
                        if (option != selectedFilter) onSelect(option)
                    },
                )
            }
            if (onTagFilter != null) {
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (tagReadFailed) R.string.bookshelf_annotations_read_retry else R.string.bookshelf_annotations_filter,
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onTagFilter()
                    },
                )
            }
        }
    }
}

@Composable
private fun BookshelfFilterGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val funnelPath =
            Path().apply {
                moveTo(size.width * 0.16f, size.height * 0.24f)
                lineTo(size.width * 0.84f, size.height * 0.24f)
                lineTo(size.width * 0.57f, size.height * 0.54f)
                lineTo(size.width * 0.57f, size.height * 0.8f)
                lineTo(size.width * 0.43f, size.height * 0.8f)
                lineTo(size.width * 0.43f, size.height * 0.54f)
                close()
            }
        drawPath(
            path = funnelPath,
            color = tint,
            style =
                Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
        )
    }
}

private fun BookshelfSort.labelRes(): Int =
    when (this) {
        BookshelfSort.ADDED -> R.string.bookshelf_sort_added
        BookshelfSort.UPDATED -> R.string.bookshelf_sort_updated
        BookshelfSort.READ -> R.string.bookshelf_sort_read
    }

private fun BookshelfFilter.labelRes(): Int =
    when (this) {
        BookshelfFilter.ALL -> R.string.bookshelf_filter_all
        BookshelfFilter.UNREAD -> R.string.bookshelf_filter_unread
        BookshelfFilter.READ -> R.string.bookshelf_filter_read
        BookshelfFilter.CAUGHT_UP -> R.string.bookshelf_filter_caught_up
        BookshelfFilter.HAS_UPDATE -> R.string.bookshelf_filter_has_update
        BookshelfFilter.DOWNLOADED -> R.string.bookshelf_filter_downloaded
        BookshelfFilter.READING -> R.string.bookshelf_filter_reading
    }
