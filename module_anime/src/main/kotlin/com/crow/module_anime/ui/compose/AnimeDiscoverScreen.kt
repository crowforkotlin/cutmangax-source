package com.crow.module_anime.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_anime.R
import com.crow.module_anime.model.entity.AnimeCategory
import java.util.Calendar
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 番剧发现页的界面状态。
 *
 * 顶栏副标题、刷新/错误、搜索层与年份弹窗全部收在这一份里：旧实现把它们散落在
 * toolbar 的 subtitle、SmartRefreshLayout、SearchView 和几个 ViewStub 上，
 * 靠 isVisible 互相压制，组合一多就会出现两个控件同时可见。
 */
data class AnimeDiscoverUiState(
    /** 顶栏副标题，即已选年份；空表示"全部" */
    val subtitle: String = "",
    val isRefreshing: Boolean = false,
    /** 首次加载失败且列表为空时为 true，用来整屏提示 */
    val isError: Boolean = false,
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchRefreshing: Boolean = false,
    /** 搜索无结果时的引导文案 */
    val searchTip: Boolean = false,
    val yearDialogVisible: Boolean = false,
    val yearSelected: Int = 0,
    /** 类别筛选项：点一次「类别」按钮后从接口拉取并缓存 */
    val categories: List<AnimeCategory> = emptyList(),
    val categorySelected: Int = 0,
    val categoryDialogVisible: Boolean = false,
)

/**
 * 番剧发现页的显示内容。
 *
 * 对应原来的 `anime_fragment.xml`：顶栏（年份 / 搜索 / 排序 / 站点）、错误提示、搜索层与年份弹窗。
 * 列表仍是 RecyclerView + PagingDataAdapter（分页、回收、加载页脚都依附于它），
 * 由调用方通过 [list] / [searchList] 传入宿主。
 *
 * 下拉刷新不在这一层：RecyclerView 在 AndroidView 里发不出 Compose 侧的嵌套滚动，
 * 由列表宿主用 SmartRefreshLayout（View 层）自己接管，见 AnimeFragment。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeDiscoverScreen(
    state: AnimeDiscoverUiState,
    onRetry: () -> Unit,
    onYearClick: () -> Unit,
    /** 类别：目前只用来探测筛选项接口是否存在 */
    onCategoryClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSortByUpdate: () -> Unit,
    onSortByPopular: () -> Unit,
    onSiteClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onSearchBack: () -> Unit,
    onYearPick: (Int, String) -> Unit,
    onYearDismiss: () -> Unit,
    onCategoryPick: (Int, AnimeCategory?) -> Unit,
    onCategoryDismiss: () -> Unit,
    list: @Composable () -> Unit,
    searchList: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 主内容一直留在组合树里：搜索层只是盖在它上面，
        // 否则每次进出搜索都会把列表（含滚动位置）销毁重建一次
        Column(modifier = Modifier.fillMaxSize()) {
            AnimeTopBar(
                subtitle = state.subtitle,
                onYearClick = onYearClick,
                onCategoryClick = onCategoryClick,
                onSearchClick = onSearchClick,
                onSortByUpdate = onSortByUpdate,
                onSortByPopular = onSortByPopular,
                onSiteClick = onSiteClick,
            )
            Box(modifier = Modifier.fillMaxSize()) {
                list()
                if (state.isError) {
                    Text(
                        text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .clickable { onRetry() }
                                .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                    )
                }
            }
        }

        if (state.searchOpen) {
            SearchLayer(
                state = state,
                onQueryChange = onSearchQueryChange,
                onSubmit = onSearchSubmit,
                onBack = onSearchBack,
                searchList = searchList,
            )
        }
    }

    if (state.yearDialogVisible) {
        YearDialog(
            selected = state.yearSelected,
            onPick = onYearPick,
            onDismiss = onYearDismiss,
        )
    }

    if (state.categoryDialogVisible) {
        CategoryDialog(
            categories = state.categories,
            selected = state.categorySelected,
            onPick = onCategoryPick,
            onDismiss = onCategoryDismiss,
        )
    }
}

/**
 * 顶栏。
 *
 * 旧实现是 MaterialToolbar + menu 资源：年份与搜索常显，更新时间 / 热度 / 站点在
 * 溢出菜单里。这里保持同样的分组，只是把菜单项换成 Compose 的 [DropdownMenu]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnimeTopBar(
    subtitle: String,
    onYearClick: () -> Unit,
    onCategoryClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSortByUpdate: () -> Unit,
    onSortByPopular: () -> Unit,
    onSiteClick: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Column {
                Text(
                    text = stringResource(R.string.anime_name),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        actions = {
            // 类别放在年份左边：现在只做接口探测，点一次看服务端有没有番剧筛选项
            TextButton(onClick = {
                menuExpanded = false
                onCategoryClick()
            }) {
                Text(text = stringResource(R.string.anime_category), fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = {
                menuExpanded = false
                onYearClick()
            }) {
                Text(text = stringResource(R.string.anime_year), fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onSearchClick) {
                Icon(
                    painter = painterResource(mangaR.drawable.base_ic_search_24dp),
                    contentDescription = stringResource(R.string.anime_search),
                )
            }
            IconButton(onClick = { menuExpanded = true }) {
                Icon(imageVector = Icons.Filled.MoreVert, contentDescription = uiString(UiR.string.base_ui_more))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(mangaR.string.mangax_update_time),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSortByUpdate()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(mangaR.string.mangax_hot),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSortByPopular()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.anime_site_setting),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSiteClick()
                    },
                )
            }
        },
        colors = MangaXThemeDefaults.topAppBarColors(),
        // 本页嵌在 MainFragment 的导航宿主里，状态栏内边距由外层统一处理
        windowInsets = WindowInsets(0, 0, 0, 0),
    )
}

/**
 * 搜索层。
 *
 * 盖在整页之上，带不透明底色：旧实现是 Material SearchView，展开时同样覆盖内容。
 * 结果列表仍由宿主用 RecyclerView 承载。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchLayer(
    state: AnimeDiscoverUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    searchList: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
    ) {
        SearchInputBar(
            query = state.searchQuery,
            onQueryChange = onQueryChange,
            onBack = onBack,
            onSubmit = onSubmit,
        )
        Box(modifier = Modifier.fillMaxSize()) {
            searchList()
            if (state.searchTip) {
                Text(
                    text = stringResource(R.string.anime_search_tips),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

/** 搜索输入框：回车即搜索，返回键收起搜索层。 */
@Composable
private fun SearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(dimensionResource(baseR.dimen.base_dp5)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription =
                    androidx.compose.ui.res
                        .stringResource(com.crow.base.R.string.base_action_back),
            )
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(text = stringResource(R.string.anime_search)) },
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            modifier =
                Modifier
                    .weight(1f)
                    .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
        )
        IconButton(onClick = onSubmit) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = stringResource(R.string.anime_search),
            )
        }
    }
}

/**
 * 年份选择弹窗。
 *
 * 选项是"全部 + 今年起往前 20 年"，与旧实现一样共 22 个；数量由代码决定而不是接口，
 * 所以用 [FlowRow] 换行、外层可滚动，不用固定列数的网格。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YearDialog(
    selected: Int,
    onPick: (Int, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = stringResource(mangaR.string.mangax_all)
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val items =
        remember(all, currentYear) {
            List(22) { index ->
                when (index) {
                    0 -> all
                    1 -> currentYear.toString()
                    else -> (currentYear - (index - 1)).toString()
                }
            }
        }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp10))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.anime_year),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = uiString(UiR.string.base_action_close))
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp10)),
                    thickness = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                FlowRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(dimensionResource(baseR.dimen.base_dp5)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    items.forEachIndexed { index, label ->
                        FilterChip(
                            selected = index == selected,
                            onClick = { onPick(index, label) },
                            label = { Text(text = label, fontWeight = FontWeight.Bold) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 类别选择弹窗。
 *
 * 选项来自筛选项接口（实测 20 项），第一项固定为「全部」；选中后按 path_word 传给列表接口的 theme 参数。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryDialog(
    categories: List<AnimeCategory>,
    selected: Int,
    onPick: (Int, AnimeCategory?) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = stringResource(mangaR.string.mangax_all)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp10))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.anime_category),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = uiString(UiR.string.base_action_close))
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp10)),
                    thickness = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                FlowRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(dimensionResource(baseR.dimen.base_dp5)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    FilterChip(
                        selected = selected == 0,
                        onClick = { onPick(0, null) },
                        label = { Text(text = all, fontWeight = FontWeight.Bold) },
                    )
                    categories.forEachIndexed { index, category ->
                        FilterChip(
                            selected = selected == index + 1,
                            onClick = { onPick(index + 1, category) },
                            label = { Text(text = category.name, fontWeight = FontWeight.Bold) },
                        )
                    }
                }
            }
        }
    }
}
