package com.crow.module_home.ui.compose

import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_home.R
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import androidx.compose.foundation.clickable
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_home.model.resp.homepage.Banner as BannerModel

/** 首页的界面状态：搜索是否展开、关键词、刷新与错误标记、抽屉头像。 */
data class HomeUiState(
    val avatar: Drawable? = null,
    val searchCreated: Boolean = false,
    val searchVisible: Boolean = false,
    val searchQuery: String = "",
    val searchTab: Int = 0,
    val searchRefreshing: Boolean = false,
    val homeRefreshing: Boolean = false,
    val contentVisible: Boolean = false,
    val errorVisible: Boolean = false,
)

/**
 * 首页。
 *
 * 对应原来的 `home_fragment.xml`：顶栏（头像 / 公告 / 搜索）、下拉刷新容器、
 * 轮播与推荐内容、错误提示，以及盖在整页之上的搜索层。
 * 轮播与正文本来就是 Compose（[Banner] / [Body]），这里把它们收进同一棵组合树，
 * 不再经由 ComposeView 中转。
 *
 * 搜索层里的 ViewPager2 由 [searchShell] 传入：它承载两个搜索子 Fragment，
 * 不能随搜索开关反复销毁重建，所以只在第一次打开搜索后创建、之后一直保留组合。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    scrollState: ScrollState,
    banners: MutableState<List<BannerModel>>,
    recommend: MutableState<List<RecComicsResult>>,
    topics: MutableState<List<Topices>>,
    onOpenDrawer: () -> Unit,
    onNotice: () -> Unit,
    onSearch: () -> Unit,
    onSearchBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onSearchTabChange: (Int) -> Unit,
    onSearchRefresh: () -> Unit,
    onHomeRefresh: () -> Unit,
    onRetry: () -> Unit,
    onBannerClick: (BannerModel) -> Unit,
    onRecommendClick: (name: String, pathword: String) -> Unit,
    onTopicClick: (Topices) -> Unit,
    onRecommendRefresh: () -> Unit,
    searchShell: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (!state.searchVisible) {
            Column(modifier = Modifier.fillMaxSize()) {
                HomeTopBar(
                    avatar = state.avatar,
                    onOpenDrawer = onOpenDrawer,
                    onNotice = onNotice,
                    onSearch = onSearch,
                )
                PullToRefreshBox(
                    isRefreshing = state.homeRefreshing,
                    onRefresh = onHomeRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 始终保留一个可滚动容器：内容还没到时也要能下拉重试
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        if (state.contentVisible) {
                            BannerHost(banners = banners, onClick = onBannerClick)
                            Body(
                                _recommend = recommend,
                                _topics = topics,
                                onClickRecommendRefresh = onRecommendRefresh,
                                onClickRecomend = onRecommendClick,
                                onClickTopic = onTopicClick,
                            )
                        }
                    }
                    if (state.errorVisible) {
                        Text(
                            text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clickable { onRetry() }
                                .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                        )
                    }
                }
            }
        }

        if (state.searchCreated) {
            SearchShell(
                state = state,
                onBack = onSearchBack,
                onQueryChange = onQueryChange,
                onSubmit = onSearchSubmit,
                onTabChange = onSearchTabChange,
                onRefresh = onSearchRefresh,
                shell = searchShell,
            )
        }
    }
}

/** 顶栏：左侧头像是抽屉入口，右侧是公告与搜索。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    avatar: Drawable?,
    onOpenDrawer: () -> Unit,
    onNotice: () -> Unit,
    onSearch: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.home_homepage),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        navigationIcon = {
            IconButton(onClick = onOpenDrawer) {
                if (avatar == null) {
                    Icon(
                        painter = painterResource(mangaR.drawable.mangax_ic_user_24dp),
                        contentDescription = stringResource(R.string.home_mine),
                        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                    )
                } else {
                    // 头像由 Coil 解成 Drawable（要走圆角裁剪与尺寸压缩），Compose 侧没有
                    // 等价的同步入口，这里用 ImageView 承载同一个 Drawable。
                    AndroidView(
                        factory = { ctx -> ImageView(ctx) },
                        update = { view -> view.setImageDrawable(avatar) },
                        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = onNotice) {
                Icon(
                    painter = painterResource(R.drawable.home_ic_notice_24dp),
                    contentDescription = stringResource(R.string.home_notice),
                )
            }
            IconButton(onClick = onSearch) {
                Icon(
                    painter = painterResource(mangaR.drawable.base_ic_search_24dp),
                    contentDescription = stringResource(R.string.home_search),
                )
            }
        },
        colors = MangaXThemeDefaults.topAppBarColors(),
        // 本页嵌在 MainFragment 的导航宿主里，状态栏内边距由外层统一处理
        windowInsets = WindowInsets(0, 0, 0, 0),
    )
}

/** 轮播图默认比例：站内轮播原图约 900×435 */
private const val DEFAULT_BANNER_RATIO = 900f / 435f

/**
 * 轮播：高度按实际图片比例算。
 *
 * 旧布局写死 1.875，而站内轮播图是 900×435（约 2.07），比例不一致时
 * [ContentScale.Crop] 会把左右两侧切掉。这里在图片加载完成后拿真实宽高换算比例，
 * 让框和图一致 —— 刚好铺满，不裁边。
 */
@Composable
private fun BannerHost(banners: MutableState<List<BannerModel>>, onClick: (BannerModel) -> Unit) {
    var bannerRatio by remember { mutableStateOf(DEFAULT_BANNER_RATIO) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(bannerRatio),
    ) {
        Banner(
            _banners = banners,
            onClick = onClick,
            onImageSize = { width, height ->
                if (height > 0) {
                    bannerRatio = (width.toFloat() / height).coerceIn(1.2f, 3.5f)
                }
            },
        )
    }
}

/**
 * 搜索层。
 *
 * 隐藏时整层缩成 0 尺寸而不是从组合里移除：里面是 ViewPager2 与两个搜索子 Fragment，
 * 移除会让它们随每次进出搜索重新创建，分页数据与关键词都会丢。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchShell(
    state: HomeUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onTabChange: (Int) -> Unit,
    onRefresh: () -> Unit,
    shell: @Composable () -> Unit,
) {
    val modifier = if (state.searchVisible) {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    } else {
        Modifier.size(0.dp)
    }

    Column(modifier = modifier) {
        if (state.searchVisible) {
            SearchInputBar(
                query = state.searchQuery,
                onQueryChange = onQueryChange,
                onBack = onBack,
                onSubmit = onSubmit,
            )
            TabRow(selectedTabIndex = state.searchTab) {
                Tab(
                    selected = state.searchTab == 0,
                    onClick = { onTabChange(0) },
                    text = { Text(text = stringResource(R.string.home_comic), fontWeight = FontWeight.Bold) },
                )
                Tab(
                    selected = state.searchTab == 1,
                    onClick = { onTabChange(1) },
                    text = { Text(text = stringResource(R.string.home_novel), fontWeight = FontWeight.Bold) },
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.searchRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            shell()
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(dimensionResource(baseR.dimen.base_dp5)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(text = stringResource(R.string.home_search)) },
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp5)),
        )
        IconButton(onClick = onSubmit) {
            Icon(imageVector = Icons.Filled.Search, contentDescription = stringResource(R.string.home_search))
        }
    }
}
