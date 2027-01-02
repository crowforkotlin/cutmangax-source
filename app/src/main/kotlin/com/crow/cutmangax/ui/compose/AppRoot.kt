package com.crow.cutmangax.ui.compose

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.SuccessFeedbackHost
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getOriginalCover
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.tools.extensions.rememberWindowSizeClass
import com.crow.mangax.ui.compose.LocalEmbeddedDetail
import com.crow.mangax.ui.compose.animation.DestinationTapState
import com.crow.mangax.ui.compose.animation.SlideDirection
import com.crow.mangax.ui.compose.animation.TabSlideAxis
import com.crow.mangax.ui.compose.animation.TabSlidePager
import com.crow.mangax.ui.compose.animation.pageEnterTween
import com.crow.mangax.ui.compose.animation.pageExitTween
import com.crow.mangax.ui.compose.animation.resolveDestinationTap
import com.crow.mangax.ui.compose.animation.slideOffsetPx
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_anime.ui.compose.AnimeBrowsePane
import com.crow.module_anime.ui.compose.AnimeCategoryRoute
import com.crow.module_anime.ui.compose.AnimeInfoRoute
import com.crow.module_book.ui.compose.ComicDownloadRoute
import com.crow.module_book.ui.compose.ComicDownloadRouteNav
import com.crow.module_book.ui.compose.ComicInfoRoute
import com.crow.module_book.ui.compose.DownloadManagerRoute
import com.crow.module_book.ui.compose.LocalBookAuthorClick
import com.crow.module_book.ui.compose.NovelDownloadRoute
import com.crow.module_book.ui.compose.NovelInfoRoute
import com.crow.module_bookshelf.ui.compose.BookshelfRoute
import com.crow.module_discover.ui.compose.BrowseRoute
import com.crow.module_discover.ui.compose.CategoryRoute
import com.crow.module_discover.ui.viewmodel.authorCategoryRoute
import com.crow.module_home.ui.compose.ARG_TOPIC
import com.crow.module_home.ui.compose.HomeRoute
import com.crow.module_home.ui.compose.RecommendRoute
import com.crow.module_home.ui.compose.SearchResultSelection
import com.crow.module_home.ui.compose.SearchRoute
import com.crow.module_home.ui.compose.TopicRoute
import com.crow.module_main.ui.compose.StyleableRoute
import com.crow.module_main.ui.compose.StyleableRouteNav
import com.crow.module_main.ui.compose.UpdateHistoryRoute
import com.crow.module_main.ui.compose.UpdateHistoryRouteNav
import com.crow.module_main.ui.compose.history.HistoryRoute
import com.crow.module_main.ui.compose.image.ImageScreen
import com.crow.module_main.ui.compose.settings.SettingsRoute
import com.crow.module_main.ui.compose.settings.SettingsRouteNav
import com.crow.module_main.ui.viewmodel.ImageViewModel
import com.crow.module_mine.ui.compose.LoginRoute
import com.crow.module_mine.ui.compose.LoginRouteSpec
import com.crow.module_mine.ui.compose.RegisterRoute
import com.crow.module_mine.ui.compose.RegisterRouteSpec
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_anime.R as animeR
import com.crow.module_anime.ui.compose.PATTERN as ANIME_DETAIL_PATTERN
import com.crow.module_anime.ui.compose.build as buildAnimeDetail
import com.crow.module_book.R as bookR
import com.crow.module_book.ui.compose.BASE as DOWNLOAD_BASE
import com.crow.module_bookshelf.R as bookshelfR
import com.crow.module_home.R as homeR
import com.crow.module_home.ui.compose.PATTERN as TOPIC_PATTERN
import com.crow.module_home.ui.compose.build as buildTopic
import com.crow.module_main.R as mainR
import com.crow.module_main.ui.compose.history.BASE as HISTORY_BASE

/** 一级页面的路由。NavHost 的 route 本来就是字符串，多一层密封类没有收益 */
private object AppRoute {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val BOOKSHELF = "bookshelf"
    const val ANIME = "anime"

    /** 二级覆盖栈的空根目的地：没有二级页面打开时停在这里，透明零尺寸透出底层一级页 */
    const val SECONDARY_EMPTY = "__secondary_empty__"

    // 抽屉 / 设置 / 次级页面目的地
    const val HISTORY = HISTORY_BASE
    const val SETTINGS = SettingsRouteNav.BASE
    const val DOWNLOAD = DOWNLOAD_BASE
    const val LOGIN = LoginRouteSpec.BASE
    const val REGISTER = RegisterRouteSpec.BASE

    // 首页推荐「更多」页
    const val RECOMMEND = "recommend"

    const val SEARCH = "search"
    const val ARG_SEARCH_TAB = "tab"
    const val SEARCH_PATTERN = "$SEARCH?$ARG_SEARCH_TAB={$ARG_SEARCH_TAB}"
    const val SEARCH_TAB_COMIC = "comic"
    const val SEARCH_TAB_NOVEL = "novel"
    const val SEARCH_TAB_ANIME = "anime"

    /** 拼搜索页目的地；tab 是上面三个常量之一 */
    fun searchRoute(tab: String) = "$SEARCH?$ARG_SEARCH_TAB=$tab"

    const val COMIC_DETAIL = "detail/comic"
    const val ARG_OFFLINE = "offline"
    const val COMIC_DETAIL_PATTERN = "$COMIC_DETAIL/{pathword}/{name}?$ARG_OFFLINE={$ARG_OFFLINE}"
    const val CATEGORY_COMIC = "category/comic"
    const val CATEGORY_NOVEL = "category/novel"
    const val CATEGORY_NOVEL_PATTERN = "$CATEGORY_NOVEL?theme={theme}&title={title}&author={author}"
    const val CATEGORY_COMIC_PATTERN = "$CATEGORY_COMIC?theme={theme}&title={title}&author={author}"
    const val ANIME_CATEGORY = "category/anime"
    const val ANIME_CATEGORY_PATTERN = "$ANIME_CATEGORY?theme={theme}&title={title}"
    const val ARG_THEME = "theme"
    const val ARG_TITLE = "title"

    const val NOVEL_DOWNLOAD = "download/novel"
    const val NOVEL_DOWNLOAD_PATTERN = "$NOVEL_DOWNLOAD/{pathword}/{name}"
    const val NOVEL_DETAIL = "detail/novel"
    const val NOVEL_DETAIL_PATTERN = "$NOVEL_DETAIL/{pathword}/{name}?$ARG_OFFLINE={$ARG_OFFLINE}"

    // 封面全屏预览页
    const val IMAGE_PREVIEW = "image/preview"
    const val IMAGE_PREVIEW_PATTERN = "$IMAGE_PREVIEW/{image_url}/{name}"

    // 路由实参名
    const val ARG_PATHWORD = "pathword"
    const val ARG_NAME = "name"
    const val ARG_IMAGE_URL = "image_url"
}

/** 一级导航项：底栏与侧栏共用 */
private class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
)

private val topLevelDestinations =
    listOf(
        TopLevelDestination(AppRoute.HOME, homeR.string.home_homepage, mainR.drawable.main_ic_home_24dp),
        TopLevelDestination(AppRoute.DISCOVER, homeR.string.home_browse, mainR.drawable.main_ic_discover_24dp),
        TopLevelDestination(AppRoute.BOOKSHELF, bookshelfR.string.bookshelf_name, mainR.drawable.main_ic_bookshelf_24dp),
    )

/** 侧栏图标按钮的尺寸：顶部/底部留白都以它为单位 */
private val RAIL_ICON = 24.dp

/**
 * 应用外壳：两层常驻导航栈。
 *
 * 第一层常驻三个一级页面与窄屏底栏 / 宽屏侧栏，打开详情/搜索等二级页面时第一层既不销毁
 * 也不隐藏侧栏，因此内容区宽高永不变化、返回时列表滚动位置零漂移；
 * 第二层为独立的 [NavHost]，全屏覆盖在第一层之上，系统返回键按「二级栈 > 回到起始一级页」依次接管。
 */
@Composable
fun AppRoot() {
    val secondaryNavController = rememberNavController()
    val useRail = rememberWindowSizeClass().isWidthAtLeastMedium
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val doubleTapTimeoutMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis

    val homeVm: com.crow.module_home.ui.viewmodel.HomeViewModel = koinViewModel()
    val mangaXVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)
    val account by mangaXVm.mAccount.collectAsStateWithLifecycle()
    val avatar = rememberAvatar(account?.mIcon)

    val defaultTab = remember { startRoute() }
    var selectedTopTab by rememberSaveable { mutableStateOf(defaultTab) }
    // 一级页面首次选中时同步挂载，不能等 LaunchedEffect：否则新页会晚一帧出现空白
    val mountedTabs = remember { mutableStateListOf(selectedTopTab) }
    var destinationTapState by remember { mutableStateOf(DestinationTapState()) }
    // 回顶请求号只保存在当前组合内，按路由递增，避免隐藏页收到其他页面的请求
    val retopRequests = remember { mutableStateMapOf<String, Int>() }
    // 横滑、返回等非点击切换要断开上一次点击，防止跨页拼成双击
    val selectTopTab: (String) -> Unit = { route ->
        destinationTapState = DestinationTapState()
        if (route != selectedTopTab) {
            if (route !in mountedTabs) mountedTabs.add(route)
            selectedTopTab = route
        }
    }
    // 底栏与侧栏共用：单击立即选中，同项连续第二次且已选中才请求回顶
    val onTopDestinationClick: (String) -> Unit = { route ->
        val outcome =
            resolveDestinationTap(
                state = destinationTapState,
                route = route,
                isSelected = selectedTopTab == route,
                nowMillis = SystemClock.uptimeMillis(),
                doubleTapTimeoutMillis = doubleTapTimeoutMillis,
            )
        // 复用一级切换入口，避免重复登记 mountedTabs；再写回本次点击判定状态
        selectTopTab(route)
        destinationTapState = outcome.state
        if (outcome.shouldRetop) {
            retopRequests[route] = (retopRequests[route] ?: 0) + 1
        }
    }

    val secondaryEntry by secondaryNavController.currentBackStackEntryAsState()
    val secondaryRoute = secondaryEntry?.destination?.route
    val hasSecondary = secondaryRoute != null && secondaryRoute != AppRoute.SECONDARY_EMPTY

    // 出现二级页时断开上一次一级目的地点击
    LaunchedEffect(hasSecondary) {
        if (hasSecondary) destinationTapState = DestinationTapState()
    }

    // 登录 / 退出登录改的是 DataStore 与数据库，切页或从登录页退回时重新同步账号状态
    LaunchedEffect(selectedTopTab, secondaryRoute) {
        mangaXVm.reloadAccount()
    }

    // 返回键归属：二级栈不为空时由 NavHost 自己消费；回到一级层后若不在起始页，先回起始页再交还系统退出
    BackHandler(enabled = !hasSecondary && selectedTopTab != defaultTab) {
        selectTopTab(defaultTab)
    }

    val onAvatarClick: () -> Unit = {
        secondaryNavController.navigate(if (account != null) AppRoute.SETTINGS else AppRoute.LOGIN)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SuccessFeedbackHost()
        // ---- 第一层：常驻一级框架 ----
        Scaffold(
            containerColor = MangaXThemeDefaults.pageBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MangaXThemeDefaults.navigationContainer) {
                        topLevelDestinations.forEach { destination ->
                            val selected = selectedTopTab == destination.route
                            val tint by animateColorAsState(
                                targetValue =
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                animationSpec = pageEnterTween(),
                                label = "navTint",
                            )
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onTopDestinationClick(destination.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = stringResource(destination.labelRes),
                                        tint = tint,
                                    )
                                },
                                label = {
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = fadeIn(pageEnterTween()) + expandVertically(pageEnterTween()),
                                        exit = fadeOut(pageEnterTween()) + shrinkVertically(pageEnterTween()),
                                    ) {
                                        Text(stringResource(destination.labelRes), color = tint)
                                    }
                                },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                // 宽屏侧栏常驻：不随二级页显隐而改变内容区宽度，消除返回时的网格重排与位置漂移
                if (useRail) {
                    NavigationRail(
                        containerColor = MangaXThemeDefaults.navigationContainer,
                        header = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + RAIL_ICON))
                                IconButton(onClick = { secondaryNavController.navigate(AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC)) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = stringResource(homeR.string.home_search),
                                    )
                                }
                                Spacer(Modifier.height(RAIL_ICON / 2))
                            }
                        },
                    ) {
                        topLevelDestinations.forEach { destination ->
                            val selected = selectedTopTab == destination.route
                            val tint by animateColorAsState(
                                targetValue =
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                animationSpec = pageEnterTween(),
                                label = "railTint",
                            )
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onTopDestinationClick(destination.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = stringResource(destination.labelRes),
                                        tint = tint,
                                    )
                                },
                                label = { Text(stringResource(destination.labelRes), color = tint) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { secondaryNavController.navigate(AppRoute.SETTINGS) }) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(homeR.string.home_settings),
                            )
                        }
                        Spacer(Modifier.height(RAIL_ICON))
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                            .tabSwipe(
                                tabCount = topLevelDestinations.size,
                                selectedIndex = topLevelDestinations.indexOfFirst { it.route == selectedTopTab },
                                // 横屏或侧栏禁用一级根横滑：横屏窄窗口即使保留底栏也禁用，竖屏底栏保留原手势，二级页保持隔离
                                enabled = !hasSecondary && !useRail && !isLandscape,
                                onTabSelect = { index ->
                                    topLevelDestinations.getOrNull(index)?.let { selectTopTab(it.route) }
                                },
                            ),
                ) {
                    // 一级页面按导航布局选轴：底栏横向，侧栏纵向；240ms、跳过未访问/中间页、支持反向续滑
                    val selectedTopIndex =
                        topLevelDestinations.indexOfFirst { it.route == selectedTopTab }
                    val mountedTopIndices =
                        mountedTabs.map { route -> topLevelDestinations.indexOfFirst { it.route == route } }
                    TabSlidePager(
                        selectedIndex = selectedTopIndex,
                        mountedIndices = mountedTopIndices,
                        axis = if (useRail) TabSlideAxis.VERTICAL else TabSlideAxis.HORIZONTAL,
                        modifier = Modifier.fillMaxSize(),
                    ) { tabIndex ->
                        val tabRoute = topLevelDestinations[tabIndex].route
                        Surface(
                            color = MangaXThemeDefaults.pageBackground,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            when (tabRoute) {
                                AppRoute.HOME ->
                                    HomeRoute(
                                        vm = homeVm,
                                        active = selectedTopTab == AppRoute.HOME && !hasSecondary,
                                        avatar = avatar,
                                        loggedIn = account != null,
                                        onAvatarClick = onAvatarClick,
                                        onOpenSettings = { secondaryNavController.navigate(AppRoute.SETTINGS) },
                                        onNotice = { mangaXVm.sendEvent(MangaXEvent.APP_NOTICE_DIALOG) },
                                        onOpenSearch = {
                                            secondaryNavController.navigate(
                                                AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC),
                                            )
                                        },
                                        onOpenRecommend = { secondaryNavController.navigate(AppRoute.RECOMMEND) },
                                        onComicInfo = { name, pathword ->
                                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                                        },
                                        onTopic = { topic -> secondaryNavController.navigate(buildTopic(topic)) },
                                        retopRequest = retopRequests[AppRoute.HOME] ?: 0,
                                    )

                                AppRoute.DISCOVER ->
                                    BrowseRoute(
                                        active = selectedTopTab == AppRoute.DISCOVER && !hasSecondary,
                                        onComicInfo = { name, pathword ->
                                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                                        },
                                        onNovelInfo = { name, pathword ->
                                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                                        },
                                        onOpenSearch = {
                                            secondaryNavController.navigate(AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC))
                                        },
                                        animePane = { retopRequest ->
                                            AnimeBrowsePane(
                                                onAnimeInfo = { pathword, animeName ->
                                                    secondaryNavController.navigate(buildAnimeDetail(pathword, animeName))
                                                },
                                                retopRequest = retopRequest,
                                            )
                                        },
                                        retopRequest = retopRequests[AppRoute.DISCOVER] ?: 0,
                                    )

                                AppRoute.BOOKSHELF ->
                                    BookshelfRoute(
                                        active = selectedTopTab == AppRoute.BOOKSHELF && !hasSecondary,
                                        onSearch = {
                                            secondaryNavController.navigate(
                                                AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC),
                                            )
                                        },
                                        avatar = avatar,
                                        onAvatarClick = onAvatarClick,
                                        onOpenSettings = { secondaryNavController.navigate(AppRoute.SETTINGS) },
                                        onOpenDownload = { secondaryNavController.navigate(AppRoute.DOWNLOAD) },
                                        onOpenHistory = { secondaryNavController.navigate(AppRoute.HISTORY) },
                                        isLoggedIn = account != null,
                                        readingAccount = account?.mUsername.orEmpty(),
                                        recent = { novel ->
                                            com.crow.module_book.ui.compose.RecentReadingCard(
                                                account = account?.mUsername.orEmpty(),
                                                novel = novel,
                                            )
                                        },
                                        onComicInfo = { name, pathword ->
                                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                                        },
                                        onNovelInfo = { name, pathword ->
                                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                                        },
                                        retopRequest = retopRequests[AppRoute.BOOKSHELF] ?: 0,
                                    )
                            }
                        }
                    }
                }
            }
        }

        // ---- 第二层垫底：二级页存在时盖住常驻的一级框架 ----
        //
        // 从一级页面进二级页时，转场里的"上一页"是空目的地（透明），进入页淡入期间
        // 底下直接就是一级页面，看起来像主页闪了一下。垫一层一级页面同色的底，
        // 淡入就变成"在纯色上浮现"，返回时这层跟着淡出，露出真正的一级页面。
        // 出现要立即（0ms），否则淡入的头几帧还是会透出一级页面。
        // 有二级页时直接取 1（不经过动画状态），保证转场第一帧就已经挡住一级页面；
        // 没有二级页时才让上一次的值淡出，返回时这层与页面的淡出同时结束。
        val scrimFadeOut by animateFloatAsState(
            targetValue = if (hasSecondary) 1f else 0f,
            animationSpec = pageExitTween(),
            label = "secondaryScrim",
        )
        val secondaryScrim = if (hasSecondary) 1f else scrimFadeOut
        if (secondaryScrim > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = secondaryScrim }
                        .background(MangaXThemeDefaults.pageBackground),
            )
        }

        // ---- 第二层：全屏二级覆盖导航栈 ----
        NavHost(
            navController = secondaryNavController,
            startDestination = AppRoute.SECONDARY_EMPTY,
            modifier = Modifier.fillMaxSize(),
            // 进入：从切换方向一侧滑入 1/6 并淡入，260ms，统一缓动；RTL 由共享偏移函数镜像。
            //
            // 与设置页子页、标签页共用同一份时长、幅度和缓动定义，避免两处手感不一致。
            enterTransition = {
                if (targetState.destination.route == AppRoute.SECONDARY_EMPTY) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(pageEnterTween()) { width ->
                        slideOffsetPx(width, SlideDirection.FORWARD, isRtl, entering = true)
                    } + fadeIn(pageEnterTween())
                }
            },
            // 退出：向前进方向的反侧滑出 1/6 并淡出，200ms。
            //
            // 淡出本身不会露出常驻的一级页面：二级层下面垫了一层同色底（见 secondaryScrim），
            // 两个页面同时半透明时，看到的是那层底色而不是一级页面。
            exitTransition = {
                if (initialState.destination.route == AppRoute.SECONDARY_EMPTY) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(pageExitTween()) { width ->
                        slideOffsetPx(width, SlideDirection.FORWARD, isRtl, entering = false)
                    } + fadeOut(pageExitTween())
                }
            },
            // 返回：从进入方向的反侧滑回 1/6 并淡入，与进入互为镜像
            popEnterTransition = {
                if (targetState.destination.route == AppRoute.SECONDARY_EMPTY) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(pageEnterTween()) { width ->
                        slideOffsetPx(width, SlideDirection.BACKWARD, isRtl, entering = true)
                    } + fadeIn(pageEnterTween())
                }
            },
            // 被返回掉的页面朝前进方向滑出 1/6 并淡出
            popExitTransition = {
                if (initialState.destination.route == AppRoute.SECONDARY_EMPTY) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(pageExitTween()) { width ->
                        slideOffsetPx(width, SlideDirection.BACKWARD, isRtl, entering = false)
                    } + fadeOut(pageExitTween())
                }
            },
        ) {
            // 空根目的地：无二级页面时不占画面、不拦截触摸
            composable(AppRoute.SECONDARY_EMPTY) {
                Box(modifier = Modifier)
            }
            composable(LoginRouteSpec.BASE) {
                SecondaryPageHost {
                    LoginRoute(
                        onBack = { secondaryNavController.popBackStack() },
                        onRegistered = { secondaryNavController.navigate(RegisterRouteSpec.BASE) },
                    )
                }
            }
            composable(RegisterRouteSpec.BASE) {
                SecondaryPageHost {
                    RegisterRoute(
                        onBack = {
                            // 自动登录成功后直接回到发起登录的页面，失败或取消时保留登录表单。
                            val fromLogin = secondaryNavController.previousBackStackEntry?.destination?.route == AppRoute.LOGIN
                            if (fromLogin && mangaXVm.mAccount.value != null) {
                                secondaryNavController.popBackStack(AppRoute.LOGIN, inclusive = true)
                            } else {
                                secondaryNavController.popBackStack()
                            }
                        },
                        onLogin = {
                            if (secondaryNavController.previousBackStackEntry?.destination?.route == AppRoute.LOGIN) {
                                secondaryNavController.popBackStack()
                            } else {
                                secondaryNavController.navigate(AppRoute.LOGIN)
                            }
                        },
                    )
                }
            }
            composable(HISTORY_BASE) {
                SecondaryPageHost {
                    HistoryRoute(
                        onBack = { secondaryNavController.popBackStack() },
                        onComicInfo = { name, pathword ->
                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                        },
                        onNovelInfo = { name, pathword ->
                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                        },
                        onLogin = { secondaryNavController.navigate(AppRoute.LOGIN) },
                    )
                }
            }
            composable(SettingsRouteNav.BASE) {
                SecondaryPageHost {
                    SettingsRoute(
                        onBack = { secondaryNavController.popBackStack() },
                        onLogin = { secondaryNavController.navigate(AppRoute.LOGIN) },
                        onOpenUpdateHistory = { secondaryNavController.navigate(UpdateHistoryRouteNav.BASE) },
                    )
                }
            }
            composable(UpdateHistoryRouteNav.BASE) {
                SecondaryPageHost { UpdateHistoryRoute(onBack = { secondaryNavController.popBackStack() }) }
            }
            composable(StyleableRouteNav.BASE) {
                SecondaryPageHost { StyleableRoute(onBack = { secondaryNavController.popBackStack() }) }
            }
            composable(DOWNLOAD_BASE) {
                SecondaryPageHost {
                    DownloadManagerRoute(
                        onBack = { secondaryNavController.popBackStack() },
                        onComicInfo = { name, pathword, offlineOnly ->
                            secondaryNavController.navigateDetail(
                                pathword = pathword,
                                name = name,
                                isNovel = false,
                                offline = offlineOnly,
                            )
                        },
                        onNovelInfo = { name, pathword, offlineOnly ->
                            secondaryNavController.navigateDetail(
                                pathword = pathword,
                                name = name,
                                isNovel = true,
                                offline = offlineOnly,
                            )
                        },
                    )
                }
            }
            composable(
                route = ComicDownloadRouteNav.PATTERN,
                arguments =
                    listOf(
                        navArgument(ComicDownloadRouteNav.ARG_DOWNLOAD) { type = NavType.StringType },
                        navArgument(ComicDownloadRouteNav.ARG_BOOK_UUID) { type = NavType.StringType },
                        navArgument(ComicDownloadRouteNav.ARG_BOOK_NAME) { type = NavType.StringType },
                        navArgument(ComicDownloadRouteNav.ARG_PATH_WORD) { type = NavType.StringType },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    ComicDownloadRoute(
                        downloadJson = entry.arguments?.getString(ComicDownloadRouteNav.ARG_DOWNLOAD).orEmpty(),
                        bookUuid = entry.arguments?.getString(ComicDownloadRouteNav.ARG_BOOK_UUID).orEmpty(),
                        bookName = entry.arguments?.getString(ComicDownloadRouteNav.ARG_BOOK_NAME).orEmpty(),
                        pathword = entry.arguments?.getString(ComicDownloadRouteNav.ARG_PATH_WORD).orEmpty(),
                        onBack = { secondaryNavController.popBackStack() },
                    )
                }
            }
            composable(
                route = TOPIC_PATTERN,
                arguments = listOf(navArgument(ARG_TOPIC) { type = NavType.StringType }),
            ) { entry ->
                SecondaryPageHost {
                    TopicRoute(
                        topicJson = entry.arguments?.getString(ARG_TOPIC).orEmpty(),
                        onBack = { secondaryNavController.popBackStack() },
                        onComicInfo = { name, pathword ->
                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                        },
                    )
                }
            }
            composable(
                route = ANIME_DETAIL_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    AppDetailContent(
                        tab = 2,
                        path = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                        name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                        offline = false,
                        navigation = secondaryNavController,
                        onBack = { secondaryNavController.popBackStack() },
                    )
                }
            }
            composable(
                route = AppRoute.ANIME_CATEGORY_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_THEME) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument(AppRoute.ARG_TITLE) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    AnimeCategoryRoute(
                        title = entry.arguments?.getString(AppRoute.ARG_TITLE).orEmpty(),
                        theme = entry.arguments?.getString(AppRoute.ARG_THEME).orEmpty(),
                        onBack = { secondaryNavController.popBackStack() },
                        onAnimeInfo = { pathword, name ->
                            secondaryNavController.navigate(buildAnimeDetail(pathword, name))
                        },
                    )
                }
            }
            composable(AppRoute.RECOMMEND) {
                SecondaryPageHost {
                    RecommendRoute(
                        vm = homeVm,
                        onBack = { secondaryNavController.popBackStack() },
                        onComicInfo = { name, pathword ->
                            secondaryNavController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                        },
                    )
                }
            }
            composable(
                route = AppRoute.SEARCH_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_SEARCH_TAB) {
                            type = NavType.StringType
                            defaultValue = AppRoute.SEARCH_TAB_COMIC
                        },
                    ),
            ) { entry ->
                val initialTab =
                    when (entry.arguments?.getString(AppRoute.ARG_SEARCH_TAB)) {
                        AppRoute.SEARCH_TAB_NOVEL -> 1
                        AppRoute.SEARCH_TAB_ANIME -> 2
                        else -> 0
                    }
                SecondaryPageHost {
                    SearchDetailHost(
                        initialTab = initialTab,
                        historyAccount = account?.mUsername.orEmpty(),
                        navigation = secondaryNavController,
                    )
                }
            }
            composable(
                route = AppRoute.COMIC_DETAIL_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_OFFLINE) {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    AppDetailContent(
                        tab = 0,
                        path = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                        name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                        offline = entry.arguments?.getBoolean(AppRoute.ARG_OFFLINE) ?: false,
                        navigation = secondaryNavController,
                        onBack = { secondaryNavController.popBackStack() },
                    )
                }
            }
            composable(
                route = AppRoute.CATEGORY_COMIC_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_THEME) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("author") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument(AppRoute.ARG_TITLE) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    CategoryRoute(
                        title = entry.arguments?.getString(AppRoute.ARG_TITLE).orEmpty(),
                        theme = entry.arguments?.getString(AppRoute.ARG_THEME).orEmpty(),
                        author = entry.arguments?.getString("author")?.takeIf { it.isNotBlank() },
                        initialOrdering = "-datetime_updated",
                        isNovel = false,
                        onBack = { secondaryNavController.popBackStack() },
                        onComicInfo = { name, pathword ->
                            secondaryNavController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = false)
                        },
                        onNovelInfo = { name, pathword ->
                            secondaryNavController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = true)
                        },
                    )
                }
            }
            composable(
                route = AppRoute.CATEGORY_NOVEL_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_THEME) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("author") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument(AppRoute.ARG_TITLE) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    CategoryRoute(
                        title = entry.arguments?.getString(AppRoute.ARG_TITLE).orEmpty(),
                        theme = entry.arguments?.getString(AppRoute.ARG_THEME).orEmpty(),
                        author = entry.arguments?.getString("author")?.takeIf { it.isNotBlank() },
                        initialOrdering = "-datetime_updated",
                        isNovel = true,
                        onBack = { secondaryNavController.popBackStack() },
                        onComicInfo = { name, pathword ->
                            secondaryNavController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = false)
                        },
                        onNovelInfo = { name, pathword ->
                            secondaryNavController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = true)
                        },
                    )
                }
            }
            composable(
                route = AppRoute.NOVEL_DOWNLOAD_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    NovelDownloadRoute(
                        pathword = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                        name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                        onOpenVolume = { novelPathword, volumeId, novelName ->
                            openNovelReader(context, novelPathword, volumeId, novelName)
                        },
                        onBack = { secondaryNavController.popBackStack() },
                    )
                }
            }
            composable(
                route = AppRoute.NOVEL_DETAIL_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_OFFLINE) {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    AppDetailContent(
                        tab = 1,
                        path = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                        name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                        offline = entry.arguments?.getBoolean(AppRoute.ARG_OFFLINE) == true,
                        navigation = secondaryNavController,
                        onBack = { secondaryNavController.popBackStack() },
                    )
                }
            }
            composable(
                route = AppRoute.IMAGE_PREVIEW_PATTERN,
                arguments =
                    listOf(
                        navArgument(AppRoute.ARG_IMAGE_URL) { type = NavType.StringType },
                        navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                    ),
            ) { entry ->
                SecondaryPageHost {
                    ImagePreviewHost(
                        imageUrl = entry.arguments?.getString(AppRoute.ARG_IMAGE_URL).orEmpty(),
                        name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                        onBack = { secondaryNavController.popBackStack() },
                    )
                }
            }
        }
    }
}

/** 二级全屏容器：铺实背景色并拦截穿透点击，避免误触底层一级列表 */
@Composable
private fun SecondaryPageHost(content: @Composable () -> Unit) {
    Surface(
        color = MangaXThemeDefaults.pageBackground,
        modifier =
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ).windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)),
    ) {
        content()
    }
}

/** 推入详情页（保留二级返回栈，逐层回退直至空根后回到一级页面） */
private fun NavHostController.navigateDetail(
    pathword: String,
    name: String,
    isNovel: Boolean,
    offline: Boolean = false,
) {
    val base = if (isNovel) AppRoute.NOVEL_DETAIL else AppRoute.COMIC_DETAIL
    val path = "$base/$pathword/${Uri.encode(name)}?${AppRoute.ARG_OFFLINE}=$offline"
    navigate(path)
}

/** 推入详情页并完整保留返回栈（用于 详情 → tag 分类 → 详情 链路） */
private fun NavHostController.navigateDetailKeepingBackStack(
    pathword: String,
    name: String,
    isNovel: Boolean,
) {
    val base = if (isNovel) AppRoute.NOVEL_DETAIL else AppRoute.COMIC_DETAIL
    val path = "$base/$pathword/${Uri.encode(name)}?${AppRoute.ARG_OFFLINE}=false"
    navigate(path)
}

/** 直接打开轻小说阅读器：已缓存的卷在阅读器里会走本地文本，断网也能读 */
private fun openNovelReader(
    context: android.content.Context,
    pathword: String,
    volumeId: String,
    name: String,
) {
    context.startActivity(
        Intent(context, com.crow.module_book.ui.activity.NovelReaderActivity::class.java).apply {
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_PATH_WORD, pathword)
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_BOOK_NAME, name)
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_VOLUME_ID, volumeId)
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_CHAPTER_INDEX, 0)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    )
}

/** 推入封面全屏预览页。图片地址可能带查询参数，与书名一并走 URL 编码 */
private fun NavHostController.navigateImagePreview(
    imageUrl: String,
    name: String,
) {
    // 路径参数不能为空，否则导航无法匹配。
    val encodedUrl = Uri.encode(imageUrl.ifBlank { " " })
    val encodedName = Uri.encode(name.ifBlank { " " })
    navigate("${AppRoute.IMAGE_PREVIEW}/$encodedUrl/$encodedName")
}

/**
 * 抽屉头像。
 *
 * 头像走 Coil 解码成 Drawable（要圆角裁剪与尺寸压缩），Compose 侧没有等价同步入口，
 * 所以用 AndroidView 承载 ImageView，与首页顶栏头像的做法一致。
 */
@Composable
private fun rememberAvatar(icon: String?): Drawable? {
    val avatarSize = LocalResources.current.getDimension(baseR.dimen.base_dp76)
    var avatar by remember { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(icon, avatarSize) {
        // 退出登录后 icon 为空：必须清掉旧头像，否则顶栏还显示上一个账号的头像
        if (icon.isNullOrBlank()) {
            avatar = null
            return@LaunchedEffect
        }
        loadIcon(icon, avatarSize) { drawable -> avatar = drawable }
    }
    return avatar
}

/** 用户设置的初始页面对应的一级路由 */
private fun startRoute(): String =
    when (MangaXPreferencesConfig.mStartPage) {
        1 -> AppRoute.DISCOVER
        2 -> AppRoute.BOOKSHELF
        // 番剧已并入浏览页的 tab，旧设置里的"番剧"起始页落到浏览页
        3 -> AppRoute.DISCOVER
        else -> AppRoute.HOME
    }

/**
 * 封面全屏预览宿主。
 *
 * 从 ImageFragment 搬过来：地址改写、保存权限、写文件与状态栏明暗都留在宿主层，
 * 渲染交给 [ImageScreen]。route 参数是 URL 编码过的，Navigation 会先做一次解码。
 *
 * 状态栏明暗切换不走 remember：宿主是目的地 composable，离开即销毁，onDispose 恢复即可。
 */
@Composable
private fun ImagePreviewHost(
    imageUrl: String,
    name: String,
    onBack: () -> Unit,
) {
    androidx.compose.runtime.key(imageUrl, name) {
        ImagePreviewContent(imageUrl, name, onBack)
    }
}

@Composable
private fun ImagePreviewContent(
    imageUrl: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val resources = LocalResources.current
    val imageVm: ImageViewModel = koinViewModel()
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var pendingPermission by remember { mutableStateOf<Bitmap?>(null) }

    // 「原图」开关与代理改写在进页面时取一次，与 Fragment 版 lazy 语义一致
    val finalUrl =
        remember(imageUrl) {
            if (imageUrl.isBlank()) return@remember ""
            val url =
                if (MangaXPreferencesConfig.mCoverOriginal) {
                    getOriginalCover(imageUrl)
                } else {
                    imageUrl
                }
            val parsed = url.toUri()
            if (parsed.host.isNullOrBlank() ||
                !(parsed.scheme.equals("http", ignoreCase = true) || parsed.scheme.equals("https", ignoreCase = true))
            ) {
                return@remember ""
            }
            getImageUrlByProxy(url)
        }

    fun saveCover(current: Bitmap) {
        if (isSaving || bitmap !== current) return
        isSaving = true
        scope.launch {
            try {
                imageVm.saveBitmapToDCIM(context, current, name).collect { state ->
                    state.second
                        .doOnSuccess {
                            toast(resources.getString(UiR.string.base_ui_saved, state.first), false)
                        }.doOnError { _, _ ->
                            toast(resources.getString(mainR.string.main_save_failure))
                        }
                }
            } finally {
                isSaving = false
            }
        }
    }
    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { permissions ->
            val current = pendingPermission
            pendingPermission = null
            if (current != null && permissions.isNotEmpty() && permissions.values.all { it }) {
                saveCover(current)
            } else if (current != null) {
                toast(resources.getString(mainR.string.main_permission_tips))
                // 勾了"不再询问"之后系统不会再弹框，只能引导去应用详情页手动开
                if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE) == false ||
                    activity?.shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE) == false
                ) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).also {
                            it.data = "package:${context.packageName}".toUri()
                        },
                    )
                }
            }
        }

    // 本页底色是黑的，状态栏图标必须用浅色，否则深色主题下会看不清；
    // 离开页面恢复系统判定，避免把深色泄漏给上一个页面
    DisposableEffect(Unit) {
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(window, window.decorView) }
        insetsController?.isAppearanceLightStatusBars = false
        onDispose {
            insetsController?.isAppearanceLightStatusBars = !MangaXThemeExt.isDarkMode()
        }
    }

    MangaXTheme {
        ImageScreen(
            url = finalUrl,
            isSaving = isSaving,
            canSave = name.isNotBlank() && pendingPermission == null,
            onBack = onBack,
            onSave = {
                val current = bitmap
                if (current != null && finalUrl.isNotBlank() && name.isNotBlank() && !isSaving && pendingPermission == null) {
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        saveCover(current)
                    } else {
                        pendingPermission = current
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE),
                        )
                    }
                }
            },
            onImageLoaded = { decoded -> bitmap = decoded },
        )
    }
}

/** 横向空间足够时保留搜索列表，在右侧打开独立详情。 */
@Composable
private fun SearchDetailHost(
    initialTab: Int,
    historyAccount: String,
    navigation: NavHostController,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(-1) }
    var selectedPath by rememberSaveable { mutableStateOf("") }
    var selectedName by rememberSaveable { mutableStateOf("") }
    var paneOpen by rememberSaveable { mutableStateOf(false) }
    var previousAccount by rememberSaveable { mutableStateOf(historyAccount) }
    val close = { paneOpen = false }
    val clear = {
        paneOpen = false
        selectedTab = -1
        selectedPath = ""
        selectedName = ""
    }
    LaunchedEffect(historyAccount) {
        if (previousAccount != historyAccount) {
            clear()
            previousAccount = historyAccount
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val split = supportsSearchDetailPane(maxWidth.value.toInt(), maxHeight.value.toInt())
        val hasSelection = previousAccount == historyAccount && selectedTab in 0..2 && selectedPath.isNotBlank()
        val hasDetail = hasSelection && paneOpen
        val presentation = searchPanePresentation(split, hasDetail)
        val focusManager = LocalFocusManager.current
        LaunchedEffect(presentation) {
            if (presentation == SearchPanePresentation.Overlay) focusManager.clearFocus(force = true)
        }
        val open: (Int, String, String) -> Unit = { tab, name, path ->
            if (split) {
                selectedTab = tab
                selectedName = name
                selectedPath = path
                paneOpen = true
            } else {
                when (tab) {
                    0, 1 -> navigation.navigateDetail(pathword = path, name = name, isNovel = tab == 1)
                    else -> navigation.navigate(buildAnimeDetail(path, name))
                }
            }
        }
        val listWidth = searchPaneListWidth(maxWidth.value).dp
        val detailWidth = (maxWidth - listWidth - SEARCH_PANE_GAP_DP.dp).coerceAtLeast(0.dp)
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    if (presentation == SearchPanePresentation.Split) {
                        Modifier.width(listWidth).fillMaxHeight()
                    } else {
                        Modifier.fillMaxSize()
                    }.then(
                        if (presentation == SearchPanePresentation.Overlay) Modifier.clearAndSetSemantics {} else Modifier,
                    ),
            ) {
                SearchRoute(
                    initialTab = initialTab,
                    historyAccount = historyAccount,
                    onBack = { if (hasDetail) close() else navigation.popBackStack() },
                    onComicInfo = { name, path -> open(0, name, path) },
                    onNovelInfo = { name, path -> open(1, name, path) },
                    onAnimeInfo = { name, path -> open(2, name, path) },
                    selectedResult = if (hasDetail && split) SearchResultSelection(selectedTab, selectedPath) else null,
                    onResetSelection = close,
                )
            }
            if (previousAccount == historyAccount) {
                val title = stringResource(com.crow.cutmangax.R.string.search_detail_pane_title)
                AnimatedVisibility(
                    visible = hasDetail,
                    modifier =
                        Modifier.align(Alignment.CenterEnd).then(
                            if (split) {
                                Modifier.width(detailWidth).fillMaxHeight()
                            } else {
                                Modifier.fillMaxSize().pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) awaitPointerEvent()
                                    }
                                }
                            },
                        ),
                    enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 8 }),
                    exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 8 }),
                ) {
                    if (selectedTab in 0..2 && selectedPath.isNotBlank()) {
                        key(selectedTab, selectedPath) {
                            Box(modifier = Modifier.fillMaxSize().semantics { paneTitle = title }) {
                                SearchDetailPane(
                                    tab = selectedTab,
                                    path = selectedPath,
                                    name = selectedName,
                                    navigation = navigation,
                                    onClose = close,
                                )
                            }
                        }
                    }
                }
            }
        }
        BackHandler(enabled = hasDetail, onBack = close)
    }
}

/** 每个选中项持有独立的详情状态，离开组合时释放。 */
@Composable
private fun SearchDetailPane(
    tab: Int,
    path: String,
    name: String,
    navigation: NavHostController,
    onClose: () -> Unit,
) {
    val owner = rememberViewModelStoreOwner()
    CompositionLocalProvider(
        LocalViewModelStoreOwner provides owner,
        LocalEmbeddedDetail provides true,
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MangaXThemeDefaults.pageBackground) {
            AppDetailContent(
                tab = tab,
                path = path,
                name = name,
                navigation = navigation,
                onBack = onClose,
            )
        }
    }
}

/** 主导航与搜索侧栏共用详情入口，其他页面仍交给外层导航。 */
@Composable
private fun AppDetailContent(
    tab: Int,
    path: String,
    name: String,
    navigation: NavHostController,
    onBack: () -> Unit,
    offline: Boolean = false,
) {
    CompositionLocalProvider(
        LocalBookAuthorClick provides { name, author ->
            val destination = if (tab == 1) AppRoute.CATEGORY_NOVEL else AppRoute.CATEGORY_COMIC
            authorCategoryRoute(destination, name, author)?.let { navigation.navigate(it) }
        },
    ) {
        when (tab) {
            0 ->
                ComicInfoRoute(
                    pathword = path,
                    name = name,
                    offlineOnly = offline,
                    onBack = onBack,
                    onNavigateDownload = { download, uuid, bookName, pathword ->
                        navigation.navigate(ComicDownloadRouteNav.build(download, uuid, bookName, pathword))
                    },
                    onCoverPreview = { imageUrl, title -> navigation.navigateImagePreview(imageUrl, title) },
                    onTagClick = { title, tag ->
                        navigation.navigate(
                            "${AppRoute.CATEGORY_COMIC}?${AppRoute.ARG_THEME}=$tag" +
                                "&${AppRoute.ARG_TITLE}=${Uri.encode(title)}",
                        )
                    },
                )
            1 ->
                NovelInfoRoute(
                    pathword = path,
                    name = name,
                    offlineOnly = offline,
                    onBack = onBack,
                    onNavigateDownload = {
                        navigation.navigate("${AppRoute.NOVEL_DOWNLOAD}/$path/${Uri.encode(name)}")
                    },
                    onCoverPreview = { imageUrl, title -> navigation.navigateImagePreview(imageUrl, title) },
                    onTagClick = { title, tag ->
                        navigation.navigate(
                            "${AppRoute.CATEGORY_NOVEL}?${AppRoute.ARG_THEME}=$tag" +
                                "&${AppRoute.ARG_TITLE}=${Uri.encode(title)}",
                        )
                    },
                )
            2 ->
                AnimeInfoRoute(
                    pathword = path,
                    name = name,
                    onBack = onBack,
                    onCoverPreview = { imageUrl, title -> navigation.navigateImagePreview(imageUrl, title) },
                    onTagClick = { title, tag ->
                        navigation.navigate(
                            "${AppRoute.ANIME_CATEGORY}?${AppRoute.ARG_THEME}=$tag" +
                                "&${AppRoute.ARG_TITLE}=${Uri.encode(title)}",
                        )
                    },
                )
        }
    }
}
