package com.crow.module_anime.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.base.tools.extensions.WindowSizeClass
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.DetailDisplayActions
import com.crow.mangax.ui.compose.DetailGridTile
import com.crow.mangax.ui.compose.DetailKind
import com.crow.mangax.ui.compose.LoadingDetailSkeleton
import com.crow.mangax.ui.compose.detailColumnCount
import com.crow.mangax.ui.compose.rememberDetailDisplayState
import com.crow.mangax.ui.compose.theme.textOn
import com.crow.module_anime.R
import com.crow.module_anime.model.resp.chapter.AnimeChapterResult
import com.crow.base.R as baseR

/**
 * 番剧详情页的显示内容。
 *
 * 信息与章节分成两块状态：详情接口和章节接口是两个独立请求，任一方失败都不该
 * 把另一方已经拿到的内容清掉。旧实现用 visibility 组合表达这一点，很容易出现
 * "列表可见但错误提示也可见"，这里改成布尔量由渲染端统一判断。
 */
data class AnimeInfoUiState(
    val name: String = "",
    /** 已经过图片代理改写的封面地址，仅用于显示；导航时用宿主保存的原始地址。 */
    val cover: String = "",
    val company: String = "",
    val hot: String = "",
    val showTime: String = "",
    val updateTime: String = "",
    val newChapter: String = "",
    val brief: String = "",
    val themes: List<String> = emptyList(),
    val chapters: List<AnimeChapterResult> = emptyList(),
    val isLoadingInfo: Boolean = true,
    val isRefreshing: Boolean = false,
    /** 章节列表请求失败；详情还在时仍然显示详情。 */
    val isError: Boolean = false,
)

/**
 * 番剧详情页。
 *
 * 与旧布局的差异：
 * - 顶部的返回键与标题合成 [TopAppBar]，不再用悬浮按钮压在内容上；
 * - 简介原来是可折叠 AppBarLayout 的一部分，这里直接放在头部、最多 10 行，
 *   折叠交互在这个页面里没有额外信息量；
 * - 章节网格与头部共用一个 [LazyVerticalGrid]，头部用跨列的 item 占满整行，
 *   这样滚动与下拉刷新都只有一份滚动容器。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimeInfoScreen(
    state: AnimeInfoUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCoverClick: () -> Unit,
    onChapterClick: (Int) -> Unit,
    /** 点题材标签：与漫画 / 轻小说详情页一致，钻取到该题材的分类结果页 */
    onThemeClick: (String) -> Unit = {},
    /**
     * 顶栏与内容各自的状态栏 / 导航栏内边距。
     *
     * 默认值与 Material3 一致，保持 Fragment 宿主的现有观感（Fragment 的根视图已经
     * 通过 immersionPadding 消费过 insets，这里实际拿到 0）。放进 NavHost 时由外壳的
     * Scaffold 统一加内边距，Route 要显式传 0，否则会再叠一条状态栏 / 导航栏高度。
     */
    topBarWindowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
) {
    // 排序与布局偏好由共享显示状态持久化，页面只观察当前值并转发切换动作
    val displayState = rememberDetailDisplayState(DetailKind.ANIME)
    val descending = displayState.descending
    val grid = displayState.grid
    val chapterListState = rememberLazyGridState()
    val onToggleSort: () -> Unit = { displayState.toggleSort() }
    val onToggleGrid: () -> Unit = { displayState.toggleGrid() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = contentWindowInsets,
        topBar = {
            // 顶栏与漫画 / 轻小说详情页同一套：10dp 内边距、主色书名、返回用 Material 的 ArrowBack
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(topBarWindowInsets)
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription =
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_back),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Text(
                    text = state.name,
                    color = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surface),
                    fontWeight = FontWeight.Bold,
                    fontSize = dimensionResource(baseR.dimen.base_sp17).value.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .weight(1f)
                            .semantics { heading() },
                )
            }
        },
    ) { padding ->
        if (state.isLoadingInfo && !state.isError) {
            LoadingDetailSkeleton(Modifier.padding(padding))
            return@Scaffold
        }
        // 宽屏（>= 840dp）与漫画/轻小说详情页一致走左右两栏，窄屏上下排布；两侧共用同一份剧集区域
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(padding)) {
            val isWide = maxWidth >= WindowSizeClass.WIDTH_EXPANDED.dp
            val onPlayFirst = {
                if (state.chapters.isNotEmpty()) {
                    onChapterClick(0)
                }
            }
            if (isWide) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize(),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        InfoHeader(
                            state = state,
                            onCoverClick = onCoverClick,
                            onPlayFirst = onPlayFirst,
                            onThemeClick = onThemeClick,
                        )
                    }
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = onRefresh,
                        modifier =
                            Modifier
                                .weight(0.58f)
                                .fillMaxHeight(),
                    ) {
                        ChapterGrid(
                            onRetry = onRefresh,
                            chapters = state.chapters,
                            listState = chapterListState,
                            descending = descending,
                            grid = grid,
                            isError = state.isError,
                            onChapterClick = onChapterClick,
                            onToggleSort = onToggleSort,
                            onToggleGrid = onToggleGrid,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh,
                    modifier =
                        Modifier
                            .fillMaxSize(),
                ) {
                    ChapterGrid(
                        onRetry = onRefresh,
                        chapters = state.chapters,
                        listState = chapterListState,
                        descending = descending,
                        grid = grid,
                        isError = state.isError,
                        onChapterClick = onChapterClick,
                        onToggleSort = onToggleSort,
                        onToggleGrid = onToggleGrid,
                        modifier = Modifier.fillMaxSize(),
                        header = {
                            Column(Modifier.fillMaxWidth()) {
                                InfoHeader(
                                    state = state,
                                    onCoverClick = onCoverClick,
                                    onPlayFirst = onPlayFirst,
                                    onThemeClick = onThemeClick,
                                )
                                HorizontalDivider(modifier = Modifier.padding(top = 10.dp))
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 列表 / 网格共用的剧集区域。
 *
 * 列数由 [BoxWithConstraints] 拿到的容器实际宽度和 [detailColumnCount] 计算，
 * 宽屏右栏按分栏宽度排布；倒序只通过下标映射读取源列表，不复制、不改动源顺序，
 * 点击始终回传原始位置。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterGrid(
    onRetry: () -> Unit,
    chapters: List<AnimeChapterResult>,
    listState: LazyGridState,
    descending: Boolean,
    grid: Boolean,
    isError: Boolean,
    onChapterClick: (Int) -> Unit,
    onToggleSort: () -> Unit,
    onToggleGrid: () -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier) {
        val columns = detailColumnCount(width = maxWidth, grid = grid).coerceAtLeast(1)
        LazyVerticalGrid(
            state = listState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(if (grid) 10.dp else 0.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (header != null) {
                item(
                    key = "anime_info_header",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    header()
                }
            }

            if (chapters.isNotEmpty()) {
                // 复用同一个吸顶项服务宽窄布局：窄屏先随详情滚动，宽屏直接固定在右栏顶部
                stickyHeader(key = if (header == null) "anime_episode_wide" else "anime_episode_narrow") {
                    EpisodeHeader(
                        descending = descending,
                        grid = grid,
                        onToggleSort = onToggleSort,
                        onToggleGrid = onToggleGrid,
                    )
                }
            }

            if (isError) {
                item(
                    key = if (header == null) "anime_error_wide" else "anime_error_narrow",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    BrowseInlineError(onRetry = onRetry)
                }
            }

            val count = chapters.size
            items(
                count = count,
                key = { displayIndex ->
                    val sourceIndex = animeChapterSourceIndex(displayIndex, count, descending)
                    if (descending) -1 - sourceIndex else sourceIndex
                },
            ) { displayIndex ->
                // 只按显示位置换算源下标，倒序展示不做列表反转，也不生成副本
                val sourceIndex = animeChapterSourceIndex(displayIndex, count, descending)
                val chapter = chapters[sourceIndex]
                if (grid) {
                    DetailGridTile(
                        title = chapter.mName,
                        onClick = { onChapterClick(sourceIndex) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    ChapterListRow(
                        title = chapter.mName,
                        onClick = { onChapterClick(sourceIndex) },
                    )
                }
            }
        }
    }
}

/** 剧集区首行：复用原有排序与视图切换动作，并保证大字号或长标题时整行可继续增高 */
@Composable
private fun EpisodeHeader(
    descending: Boolean,
    grid: Boolean,
    onToggleSort: () -> Unit,
    onToggleGrid: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                // 吸顶后剧集会从下方滚过，必须使用不透明主题底色避免内容透出
                .background(MaterialTheme.colorScheme.surface)
                // 只设最小高度，避免大字号下标题被固定高度裁切
                .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.anime_detail_episodes_title),
            color = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surface),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { heading() },
        )
        DetailDisplayActions(
            descending = descending,
            grid = grid,
            onToggleSort = onToggleSort,
            onToggleGrid = onToggleGrid,
        )
    }
}

/** 列表模式下的整行剧集条目：主题色左对齐标题、单行省略，底部配主题分隔线 */
@Composable
private fun ChapterListRow(
    title: String,
    onClick: () -> Unit,
) {
    val playAction = stringResource(R.string.anime_detail_chapter_play_action)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = screenMatchedSp(baseR.dimen.base_sp12_5),
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = playAction,
                        onClick = onClick,
                    ).padding(horizontal = 4.dp, vertical = 12.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 头部：封面 + 五项信息 + 主操作按钮 + 题材标签 + 简介 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoHeader(
    state: AnimeInfoUiState,
    onCoverClick: () -> Unit,
    onPlayFirst: () -> Unit,
    onThemeClick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            CoverImage(
                url = state.cover,
                loading = state.isLoadingInfo,
                onClick = onCoverClick,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                InfoLine(state.company)
                InfoLine(state.hot)
                InfoLine(state.showTime)
                InfoLine(state.updateTime)
                InfoLine(state.newChapter)
            }
        }

        Spacer(Modifier.height(10.dp))
        AnimeActionRow(
            enabled = state.chapters.isNotEmpty(),
            onPlayClick = onPlayFirst,
        )

        if (state.themes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                state.themes.forEach { theme ->
                    ThemeTag(name = theme, onClick = { onThemeClick(theme) })
                }
            }
        }

        if (state.brief.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = state.brief,
                fontSize = screenMatchedSp(baseR.dimen.base_sp12),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 主操作按钮：对齐漫画 / 轻小说详情页的填充主色按钮，有剧集时可直接从第一话开播 */
@Composable
private fun AnimeActionRow(
    enabled: Boolean,
    onPlayClick: () -> Unit,
) {
    Button(
        onClick = onPlayClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.anime_start_watch),
            fontWeight = FontWeight.Bold,
            fontSize = screenMatchedSp(baseR.dimen.base_sp12_5),
        )
    }
}

/**
 * 封面卡片。
 *
 * 宽度沿用 `appComicCardWidth`：这个值由屏幕宽高算出，直接写 dp 会在
 * 平板上和漫画卡片对不齐；高度按封面比例（849 / 1200）从宽度推出。
 */
@Composable
private fun CoverImage(
    url: String,
    loading: Boolean,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val width = with(density) { appComicCardWidth.toDp() }
    val openCoverAction = stringResource(R.string.anime_detail_cover_open_action)
    val coverDescription = stringResource(R.string.anime_detail_cover_description)

    var isLoading by remember(url) { mutableStateOf(loading) }
    var progress by remember(url) { mutableIntStateOf(0) }

    // 进度监听按 url 注册在全局工厂里，离开页面必须摘掉
    DisposableEffect(url) {
        val factory =
            if (url.isNotEmpty()) {
                MangaXProgressFactory.createProgressListener(url) { _, _, percentage, _, _ ->
                    progress = percentage
                }
            } else {
                null
            }
        onDispose { factory?.removeProgressListener()?.remove() }
    }

    Card(
        modifier =
            Modifier
                .width(width)
                .aspectRatio(3f / 4f)
                .clickable(
                    role = Role.Button,
                    onClickLabel = openCoverAction,
                    onClick = onClick,
                ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(LocalContext.current)
                        .data(url)
                        .allowHardware(false)
                        .build(),
                imageLoader = app.imageLoader,
                contentDescription = coverDescription,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHigh),
                // 内缩半个描边宽度，避免 1dp 边框压住封面边缘
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(1.dp / 2f),
                onLoading = { isLoading = true },
                onSuccess = { isLoading = false },
                onError = { isLoading = false },
            )
            if (isLoading) {
                CircularProgressIndicator(
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .size(36.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = MangaXProgressFactory.formateProgress(progress),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

/** 一行信息：公司 / 热度 / 上映时间 / 更新时间 / 最新一章 */
@Composable
private fun InfoLine(text: String) {
    Text(
        text = text,
        fontSize = screenMatchedSp(baseR.dimen.base_sp12_5),
        fontWeight = FontWeight.Bold,
        // 次级强调色：作者 / 热度 / 更新时间这类"读一眼"的信息不与书名抢焦点
        color = MaterialTheme.colorScheme.secondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp10)),
    )
}

/** 题材标签：不可点击，只用来看 */
@Composable
private fun ThemeTag(
    name: String,
    onClick: () -> Unit,
) {
    // 与详情页的 tag 一致：透明底 + 1dp outline 描边 + onSurfaceVariant 文字，
    // 标签是辅助信息，不该用填充色抢简介和书名的注意力
    val shape = MaterialTheme.shapes.small
    Box(
        modifier =
            Modifier
                .clip(shape)
                // 有 onClick 才有水波纹，标签从此可点（钻取到分类页）
                .clickable(onClick = onClick)
                .border(
                    width = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outline,
                    shape = shape,
                ).padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                    vertical = dimensionResource(baseR.dimen.base_dp5),
                ),
    ) {
        Text(
            text = name,
            fontSize = screenMatchedSp(baseR.dimen.base_sp12_5),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算回 Compose 的 sp。
 *
 * detailScreenMatchedSp 是 module_book 里的私有函数，模块间不共享；这里按同一算法重算：
 * 读资源像素值，再按当前 density（含 fontScale）反算成 sp，保证与漫画 / 轻小说详情页同字号。
 */
@Composable
private fun screenMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
