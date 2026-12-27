package com.crow.module_bookshelf.ui.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_bookshelf.R
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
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

/**
 * 书架页外壳。
 *
 * 版式与浏览页一致：顶栏（标题「书架」+ 右侧搜索）、漫画/小说左右标签页、
 * 下面一行 `排序 | 收藏时间 | 更新时间 | 阅读时间 | 升/降序`。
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
) {
    Column(modifier = Modifier.fillMaxSize()) {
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

        recent()

        // 长翻译或大字号时让按钮整体换行，避免方向文字被挤成竖排。
        FlowRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = dimensionResource(baseR.dimen.base_dp10),
                        top = dimensionResource(baseR.dimen.base_dp2_5),
                        end = dimensionResource(baseR.dimen.base_dp10),
                    ),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.bookshelf_sort),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BookshelfSortField(sort, BookshelfSort.UPDATED, R.string.bookshelf_sort_updated, onSortSelect)
            BookshelfSortField(sort, BookshelfSort.ADDED, R.string.bookshelf_sort_added, onSortSelect)
            BookshelfSortField(sort, BookshelfSort.READ, R.string.bookshelf_sort_read, onSortSelect)
            TextButton(onClick = onToggleDirection) {
                Text(
                    text =
                        stringResource(
                            if (ascending) R.string.bookshelf_order_asc else R.string.bookshelf_order_desc,
                        ),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        val progress by animateFloatAsState(
            targetValue = tabIndex.toFloat(),
            animationSpec = tween(240),
            label = "shelfTab",
        )
        val widthPx =
            with(LocalDensity.current) {
                LocalConfiguration.current.screenWidthDp.dp
                    .toPx()
            }

        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = -progress * widthPx },
            ) {
                comicContent()
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = (1f - progress) * widthPx },
            ) {
                novelContent()
            }
            // 空态与错误态叠在列表上，而不是替换列表：两个列表都要留在视图树里，
            // 否则切回漫画 / 小说时滚动位置和分页数据都会丢。
            // 三者互斥：未登录 > 加载失败 > 未收藏，否则登录状态刚变化时两段文字会叠在一起。
            if (!isLoggedIn) {
                Text(
                    text = stringResource(R.string.bookshelf_need_login),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            } else if (isError) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(mangaR.string.mangax_loading_error),
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onRetry) {
                        Text(stringResource(mangaR.string.mangax_retry))
                    }
                }
            } else if (isEmpty) {
                Text(
                    text =
                        stringResource(
                            if (isComicTab) R.string.bookshelf_empty_comic else R.string.bookshelf_empty_novel,
                        ),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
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
        label = { Text(stringResource(labelRes), fontWeight = FontWeight.Bold) },
    )
}
