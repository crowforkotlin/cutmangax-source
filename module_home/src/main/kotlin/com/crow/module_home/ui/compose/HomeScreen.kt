package com.crow.module_home.ui.compose

import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.ui.compose.BrowseMessage
import com.crow.mangax.ui.compose.LoadingHomeSkeleton
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_home.R
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import com.crow.module_home.ui.viewmodel.HomeContentPolicy
import com.crow.base.R as UiR
import com.crow.mangax.R as mangaR
import com.crow.module_home.model.resp.homepage.Banner as BannerModel

/**
 * 首页的界面状态：刷新与错误标记、抽屉头像。
 *
 * 搜索已迁成独立目的地（[SearchRoute]），页内不再持有搜索层状态。
 */
data class HomeUiState(
    val avatar: Drawable? = null,
    /** 登录态：未登录时顶栏显示"登录"文字与设置按钮 */
    val loggedIn: Boolean = false,
    val homeRefreshing: Boolean = false,
    val recommendFailed: Boolean = false,
    val contentVisible: Boolean = false,
    val errorVisible: Boolean = false,
)

/**
 * 首页。
 *
 * 对应原来的 `home_fragment.xml`：顶栏（头像 / 公告 / 搜索）、下拉刷新容器、
 * 轮播与推荐内容、错误提示。搜索入口只负责跳转独立目的地，
 * 页内不再有搜索层（对应原来的 ViewPager2 + 两个搜索子 Fragment，已删除）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    active: Boolean,
    recommendCanLoad: Boolean,
    state: HomeUiState,
    scrollState: ScrollState,
    banners: MutableState<List<BannerModel>>,
    recommend: MutableState<List<RecComicsResult>>,
    topics: MutableState<List<Topices>>,
    onAvatarClick: () -> Unit,
    onNotice: () -> Unit,
    onSearch: () -> Unit,
    /** 未登录时顶栏的uiString(UiR.string.base_action_settings)入口：登录后该按钮不显示 */
    onOpenSettings: () -> Unit = {},
    onHomeRefresh: () -> Unit,
    onRetry: () -> Unit,
    onBannerClick: (BannerModel) -> Unit,
    onRecommendClick: (name: String, pathword: String) -> Unit,
    onTopicClick: (Topices) -> Unit,
    onRecommendRefresh: () -> Unit,
    onRecommendRetry: () -> Unit,
    onOpenRecommend: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HomeTopBar(
                avatar = state.avatar,
                onAvatarClick = onAvatarClick,
                onNotice = onNotice,
                onSearch = onSearch,
                onOpenSettings = onOpenSettings,
                loggedIn = state.loggedIn,
            )
            PullToRefreshBox(
                isRefreshing = state.homeRefreshing,
                onRefresh = onHomeRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val viewportHeight = maxHeight
                    // 始终保留一个可滚动容器：内容还没到时也要能下拉重试
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState),
                    ) {
                        if (state.contentVisible) {
                            // 无有效轮播时跳过 BannerHost，避免占位留下大块空白
                            if (HomeContentPolicy.hasBanners(banners.value)) {
                                BannerHost(
                                    banners = banners,
                                    onClick = onBannerClick,
                                    active = active,
                                    scrollState = scrollState,
                                    viewportHeight = viewportHeight,
                                )
                            }
                            Body(
                                recommendActive = active && !state.homeRefreshing && recommendCanLoad,
                                recommendFailed = state.recommendFailed,
                                _recommend = recommend,
                                _topics = topics,
                                onClickRecommendRefresh = onRecommendRefresh,
                                onClickRecommendRetry = onRecommendRetry,
                                onClickOpenRecommend = onOpenRecommend,
                                onClickRecomend = onRecommendClick,
                                onClickTopic = onTopicClick,
                            )
                        } else if (state.errorVisible) {
                            BrowseMessage(
                                icon = Icons.Outlined.Warning,
                                message = stringResource(mangaR.string.mangax_loading_error),
                                onRetry = onRetry,
                            )
                        } else {
                            LoadingHomeSkeleton()
                        }
                    }
                }
            }
        }
    }
}

/** 顶栏：左侧头像是抽屉入口，右侧是公告与搜索。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    avatar: Drawable?,
    onAvatarClick: () -> Unit,
    onNotice: () -> Unit,
    onSearch: () -> Unit,
    /** 未登录时顶栏的uiString(UiR.string.base_action_settings)入口：登录后该按钮不显示 */
    onOpenSettings: () -> Unit = {},
    loggedIn: Boolean = false,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.home_homepage),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        navigationIcon = {},
        actions = {
            IconButton(onClick = onNotice) {
                // 公告用 Material 的 Notifications：与浏览页搜索图标同一套，换主题色时一起变
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = stringResource(R.string.home_notice),
                )
            }
            IconButton(onClick = onSearch) {
                // 与浏览页同一个搜索图标
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.home_search),
                )
            }
            // 未登录才给设置入口；登录后收起，搜索按钮直接贴着头像
            if (!loggedIn) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.home_settings),
                    )
                }
            }
            IconButton(onClick = onAvatarClick) {
                // 未登录：文字入口；已登录：头像铺满按钮。两个分支的点击都是「打开侧滑栏」——
                // 登录功能还没迁移，这里不做真正的登录跳转
                if (!loggedIn) {
                    Text(
                        text = stringResource(R.string.home_login),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                } else if (avatar == null) {
                    // 已登录但头像还没下载好：先用应用图标当默认头像（与关于页、失效时的个人信息页同一个图）
                    Image(
                        painter = painterResource(mangaR.drawable.base_icon_app),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                } else {
                    // 头像由 Coil 解成 Drawable（已做圆形与尺寸压缩），Compose 侧没有等价的同步入口，
                    // 这里用 ImageView 承载同一个 Drawable，并让它铺满按钮再裁成圆形
                    AndroidView(
                        factory = { ctx -> ImageView(ctx) },
                        update = { view ->
                            view.setImageDrawable(avatar)
                            view.scaleType = ImageView.ScaleType.CENTER_CROP
                        },
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                    )
                }
            }
        },
        colors = MangaXThemeDefaults.topAppBarColors(),
        // 本页嵌在 MainFragment 的导航宿主里，状态栏内边距由外层统一处理
        windowInsets = WindowInsets(0, 0, 0, 0),
    )
}

/** 轮播图默认比例：站内轮播原图约 900×435 */
private const val DEFAULT_BANNER_RATIO = 900f / 435f

internal fun topicBannerHeight(
    width: Float,
    ratio: Float,
    limit: Float,
): Float = if (ratio.isFinite() && ratio > 0f) minOf(width.coerceAtLeast(0f) / ratio, limit.coerceAtLeast(0f)) else 0f

internal fun homeBannerSize(
    width: Float,
    viewport: Float,
    ratio: Float,
    wide: Boolean,
): Pair<Float, Float> {
    if (!ratio.isFinite() || ratio <= 0f) return 0f to 0f
    val available = (width - if (wide) 20f else 0f).coerceAtLeast(0f)
    // 短视口允许内容滚动，保留标题和指示器所需空间。
    val limit = if (wide) minOf(maxOf(120f, viewport * 0.36f), 260f) else maxOf(120f, viewport * 0.34f)
    val height = minOf(available / ratio, limit)
    return minOf(available, height * ratio) to height
}

/**
 * 轮播：高度按实际图片比例算。
 *
 * 旧布局写死 1.875，而站内轮播图是 900×435（约 2.07），比例不一致时
 * [ContentScale.Crop] 会把左右两侧切掉。这里在图片加载完成后拿真实宽高换算比例，
 * 让框和图一致 —— 刚好铺满，不裁边。
 */
@Composable
private fun BannerHost(
    banners: MutableState<List<BannerModel>>,
    onClick: (BannerModel) -> Unit,
    active: Boolean,
    scrollState: ScrollState,
    viewportHeight: androidx.compose.ui.unit.Dp,
) {
    val firstImage = banners.value.firstOrNull()?.mImgUrl
    var bannerRatio by rememberSaveable(firstImage) { mutableStateOf(DEFAULT_BANNER_RATIO) }
    var bannerHeight by remember { mutableStateOf(0) }
    val visible by remember(scrollState) { derivedStateOf { bannerHeight > 0 && scrollState.value < bannerHeight } }
    // 宽屏下若直接铺满全宽，轮播图会被拉成整屏巨幅或上下裁边；
    // >= 600dp 时保持原始宽高比居中框选 + 圆角卡片，既不失真也给下方内容留出首屏空间
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 600.dp
        val (width, height) = homeBannerSize(maxWidth.value, viewportHeight.value, bannerRatio, isWide)
        val framed = isWide || width < maxWidth.value
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isWide) 10.dp else 0.dp, vertical = if (isWide) 6.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(width.dp)
                        .height(height.dp)
                        .onSizeChanged { bannerHeight = it.height }
                        .then(if (framed) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier),
            ) {
                Banner(
                    _banners = banners,
                    autoScroll = active && visible,
                    onClick = onClick,
                    onImageSize = { width, height ->
                        if (height > 0 && banners.value.firstOrNull()?.mImgUrl == firstImage) {
                            bannerRatio = (width.toFloat() / height).coerceIn(1.2f, 3.5f)
                        }
                    },
                )
            }
        }
    }
}
