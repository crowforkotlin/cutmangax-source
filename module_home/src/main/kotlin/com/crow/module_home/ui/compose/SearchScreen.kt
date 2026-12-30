package com.crow.module_home.ui.compose

import androidx.annotation.DimenRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.appDp10
import com.crow.mangax.tools.extensions.getOriginalCover
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_home.R
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 搜索页的筛选条件。
 *
 * [value] 直接就是接口的 `type` 参数：空串表示不限字段，芯片文案与它一一对应，
 * 这样芯片选中项和请求参数之间不需要再维护一张映射表。
 */
data class SearchFilter(
    val value: String,
    @StringRes val labelRes: Int,
)

/** 搜索结果条目的显示内容。漫画与轻小说两个列表字段不同，卡片内容却是同一份。 */
data class SearchCardUiState(
    val name: String = "",
    val author: String = "",
    val hot: String = "",
    val cover: String = "",
    val updated: String = "",
)

/**
 * 搜索页（漫画 / 轻小说共用）。
 *
 * 布局对应原来的 `home_fragment_search_comic.xml` / `_novel.xml`：顶部筛选芯片、分隔线、
 * 列表与居中提示文案。列表仍是 RecyclerView（分页与回收由 PagingDataAdapter 负责），
 * 由调用方通过 [list] 传入宿主，这里只负责它周围那层壳。
 *
 * [tips] 不为空时覆盖显示在列表中央：初始是"输入关键词"的引导，查无结果时换成"没有匹配结果"。
 * 旧实现靠动画切换两个控件的可见性，这里用"有文案就盖住列表"表达同一件事，
 * 文案为空时列表自然露出，不需要再同步两处状态。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchScreen(
    filters: List<SearchFilter>,
    sort: SearchSort,
    onSort: (SearchSort) -> Unit,
    timeProgress: SearchTimeProgress?,
    onTimeContinue: () -> Unit,
    selected: SearchFilter,
    onSelect: (SearchFilter) -> Unit,
    tips: String?,
    history: List<String> = emptyList(),
    onHistoryClick: (String) -> Unit = {},
    onHistoryRemove: (String) -> Unit = {},
    onHistoryClear: () -> Unit = {},
    list: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val controlsMaxHeight = maxHeight * 0.5f
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = controlsMaxHeight).verticalScroll(rememberScrollState()),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                ) {
                    Text(
                        text = stringResource(R.string.home_search_sort),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    SearchSort.entries.forEach { option ->
                        FilterChip(
                            selected = option == sort,
                            onClick = { if (option != sort) onSort(option) },
                            label = {
                                Text(
                                    text =
                                        stringResource(
                                            when (option) {
                                                SearchSort.Relevance -> R.string.home_search_relevance
                                                SearchSort.Popular -> mangaR.string.mangax_hot
                                                SearchSort.Updated -> mangaR.string.mangax_update_time
                                            },
                                        ),
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                        )
                    }
                }
                if (sort == SearchSort.Popular) {
                    Text(
                        text = stringResource(R.string.home_search_loaded_sort_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                    )
                }
                if (sort == SearchSort.Updated && timeProgress != null) {
                    Text(
                        text =
                            stringResource(
                                R.string.home_search_time_progress,
                                timeProgress.available,
                                timeProgress.checked,
                                timeProgress.loaded,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                    )
                    if (timeProgress.loading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (timeProgress.checked < timeProgress.loaded) {
                        TextButton(onClick = onTimeContinue) {
                            Text(
                                stringResource(
                                    when {
                                        timeProgress.failed -> R.string.home_search_time_retry
                                        timeProgress.checked == 0 -> R.string.home_search_time_fetch
                                        else -> R.string.home_search_time_continue
                                    },
                                ),
                            )
                        }
                    }
                }
                // 没有任何筛选项时整行连同分隔线都不画：番剧接口只有关键词，不该留一条空标签行
                if (filters.isNotEmpty()) {
                    FlowRow(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                        horizontalArrangement =
                            Arrangement.spacedBy(
                                dimensionResource(baseR.dimen.base_dp10),
                                Alignment.CenterHorizontally,
                            ),
                    ) {
                        filters.forEach { filter ->
                            // 筛选 chip 用默认 M3 InputChip —— 未选中透明底 + outline 描边，
                            // 选中时描边消失并出现勾选标记，文字从 onSurfaceVariant 变成 onSurface
                            InputChip(
                                selected = filter == selected,
                                onClick = { onSelect(filter) },
                                label = {
                                    Text(
                                        text = stringResource(filter.labelRes),
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier =
                            Modifier.padding(
                                start = dimensionResource(baseR.dimen.base_dp10),
                                top = dimensionResource(baseR.dimen.base_dp5),
                                end = dimensionResource(baseR.dimen.base_dp10),
                                bottom = dimensionResource(baseR.dimen.base_dp1),
                            ),
                        thickness = dimensionResource(baseR.dimen.base_dp1),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                list()
                SearchTips(
                    tips = tips,
                    history = history,
                    onHistoryClick = onHistoryClick,
                    onHistoryRemove = onHistoryRemove,
                    onHistoryClear = onHistoryClear,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

/**
 * 居中提示文案：淡入淡出切换（引导 → 查无结果、文案 → 列表），比直接闪现可读。
 *
 * 独立成函数是因为调用点位于 Column 作用域内，直接写 AnimatedVisibility
 * 会命中 ColumnScope 的扩展重载（要求显式接收者）而编译失败。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchTips(
    tips: String?,
    history: List<String>,
    onHistoryClick: (String) -> Unit,
    onHistoryRemove: (String) -> Unit,
    onHistoryClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = tips != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 220)),
        exit = fadeOut(animationSpec = tween(durationMillis = 120)),
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // 小屏或大字号下提示区可能超过可视高度，纵向滚动保证历史词条都能到达
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = tips.orEmpty(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (history.isNotEmpty()) {
                Spacer(modifier = Modifier.height(dimensionResource(baseR.dimen.base_dp15)))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_search_history),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onHistoryClear) {
                        Text(text = stringResource(baseR.string.base_action_clear))
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(
                            dimensionResource(baseR.dimen.base_dp8),
                            Alignment.CenterHorizontally,
                        ),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp4)),
                ) {
                    history.forEach { entry ->
                        // 用带描边的 Surface 承载两个并列点击区：搜索与删除互不嵌套，
                        // 删除点击不会冒泡触发搜索；文字与按钮共用同一容器边界，避免超长词挤掉按钮
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border =
                                BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                ),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier =
                                        Modifier
                                            // fill=false 让短词按内容收紧，长词最多占满剩余宽度并省略
                                            .weight(1f, fill = false)
                                            // 固定 48dp 热区不随 screenMatch 尺寸缩放，保证最小触控面积
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable(role = Role.Button) { onHistoryClick(entry) }
                                            .padding(start = 12.dp, end = 4.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = entry,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        // 视觉省略不影响读屏语义，语义层始终保留完整词条
                                        modifier =
                                            Modifier.clearAndSetSemantics {
                                                text = AnnotatedString(entry)
                                            },
                                    )
                                }
                                IconButton(
                                    onClick = { onHistoryRemove(entry) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription =
                                            stringResource(
                                                R.string.home_search_history_remove_entry,
                                                entry,
                                            ),
                                        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp16)),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 搜索结果卡片。
 *
 * 对应原来的 `home_fragment_search_rv.xml`：封面卡片 + 书名 + 作者 + 热度。
 * 封面比例取 849 / 1200（约 3 : 4），
 * 字号走 dimens 反算而不是写死 sp，否则 screenMatch 生成的各屏宽字号会对不上。
 */
@Composable
fun SearchListItem(
    state: SearchCardUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val cardWidth = with(density) { (appComicCardWidth - appDp10).toDp() }

    // 书名可能是繁体：设置里开了简繁转换就转一次（转换是 suspend 的，只能放协程里）
    var name by remember(state.name) { mutableStateOf(state.name) }
    LaunchedEffect(state.name) {
        name =
            if (MangaXPreferencesConfig.mChineseConvert) {
                MangaXChineseConverter.convert(state.name)
            } else {
                state.name
            }
    }

    Column(
        modifier =
            modifier.padding(
                horizontal = dimensionResource(baseR.dimen.base_dp5),
                vertical = dimensionResource(baseR.dimen.base_dp12_5),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            onClick = onClick,
            modifier = Modifier.width(cardWidth),
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            border =
                BorderStroke(
                    width = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outlineVariant,
                ),
            elevation = CardDefaults.cardElevation(defaultElevation = dimensionResource(baseR.dimen.base_dp1)),
        ) {
            SearchCover(
                url = state.cover,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f),
            )
        }
        SearchCardText(
            text = name,
            fontSize = dimensionSp(baseR.dimen.base_sp12),
            maxLines = 2,
            minLines = 2,
            modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp2_5)),
        )
        SearchCardText(
            text = state.author,
            fontSize = dimensionSp(baseR.dimen.base_sp10),
            maxLines = 1,
            modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
        )
        SearchCardText(
            text = state.hot,
            fontSize = dimensionSp(baseR.dimen.base_sp10),
            maxLines = 1,
        )
        if (state.updated.isNotEmpty()) {
            SearchCardText(
                text = state.updated,
                fontSize = dimensionSp(baseR.dimen.base_sp10),
                maxLines = 2,
            )
        }
    }
}

/** 卡片下方的一行居中文字 */
@Composable
private fun SearchCardText(
    text: String,
    fontSize: TextUnit,
    maxLines: Int,
    minLines: Int = 1,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * 封面。
 *
 * 加载中沿用旧的百分比提示：图片加载器的 OkHttp 上挂着按 URL 索引的进度监听，
 * 卡片回收时必须注销，否则 URL 会一直留在全局表里。
 */
@Composable
private fun SearchCover(
    url: String,
    modifier: Modifier = Modifier,
) {
    var loading by remember(url) { mutableStateOf(true) }
    var progress by remember(url) { mutableIntStateOf(0) }
    val cover =
        remember(url) {
            if (MangaXPreferencesConfig.mCoverOriginal) getOriginalCover(url) else url
        }

    DisposableEffect(cover) {
        val factory =
            if (cover.isNotEmpty()) {
                MangaXProgressFactory.createProgressListener(cover) { _, _, percentage, _, _ ->
                    progress = percentage
                }
            } else {
                null
            }
        onDispose { factory?.removeProgressListener()?.remove() }
    }

    Box(modifier) {
        AsyncImage(
            model =
                ImageRequest
                    .Builder(LocalContext.current)
                    .data(cover)
                    .allowHardware(false)
                    .build(),
            imageLoader = app.imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxSize(),
            onLoading = { loading = true },
            onSuccess = { loading = false },
            onError = { loading = false },
        )
        if (loading) {
            CircularProgressIndicator(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .size(dimensionResource(baseR.dimen.base_dp36)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = MangaXProgressFactory.formateProgress(progress),
                fontSize = dimensionSp(baseR.dimen.base_sp10),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算成 Compose 的 sp。
 *
 * 同一份 `base_sp10` 在不同屏宽下并不相同（values-swXXXdp 各有一份），
 * 直接写死 sp 会和旁边仍是 XML 的控件差一截。
 */
@Composable
internal fun dimensionSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
