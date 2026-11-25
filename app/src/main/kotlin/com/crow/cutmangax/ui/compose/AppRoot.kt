package com.crow.cutmangax.ui.compose

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.tools.extensions.rememberWindowSizeClass
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_anime.ui.compose.AnimeBrowsePane
import com.crow.module_anime.ui.compose.AnimeCategoryRoute
import com.crow.module_anime.ui.compose.AnimeInfoRoute
import com.crow.module_anime.ui.compose.PATTERN as ANIME_DETAIL_PATTERN
import com.crow.module_anime.ui.compose.build as buildAnimeDetail
import com.crow.module_book.ui.compose.ComicDownloadRoute
import com.crow.module_book.ui.compose.ComicDownloadRouteNav
import com.crow.module_book.ui.compose.ComicInfoRoute
import com.crow.module_book.ui.compose.DownloadManagerRoute
import com.crow.module_book.ui.compose.NovelDownloadRoute
import com.crow.module_book.ui.compose.NovelInfoRoute
import com.crow.module_book.ui.compose.BASE as DOWNLOAD_BASE
import com.crow.module_bookshelf.ui.compose.BookshelfRoute
import com.crow.module_discover.ui.compose.BrowseRoute
import com.crow.module_discover.ui.compose.CategoryRoute
import com.crow.module_home.ui.compose.ARG_TOPIC
import com.crow.module_home.ui.compose.HomeRoute
import com.crow.module_home.ui.compose.RecommendRoute
import com.crow.module_home.ui.compose.PATTERN as TOPIC_PATTERN
import com.crow.module_home.ui.compose.SearchRoute
import com.crow.module_home.ui.compose.TopicRoute
import com.crow.module_home.ui.compose.build as buildTopic
import com.crow.module_main.ui.compose.AboutRoute
import com.crow.module_main.ui.compose.AboutRouteNav
import com.crow.module_main.ui.compose.StyleableRoute
import com.crow.module_main.ui.compose.StyleableRouteNav
import com.crow.module_main.ui.compose.UpdateHistoryRoute
import com.crow.module_main.ui.compose.UpdateHistoryRouteNav
import com.crow.module_main.ui.compose.history.BASE as HISTORY_BASE
import com.crow.module_main.ui.compose.history.HistoryRoute
import com.crow.module_main.ui.compose.settings.SettingsRoute
import com.crow.module_main.ui.compose.settings.SettingsRouteNav
import com.crow.module_mine.ui.compose.LoginRoute
import com.crow.module_mine.ui.compose.LoginRouteSpec
import com.crow.module_mine.ui.compose.MineRoute
import com.crow.module_mine.ui.compose.MineRouteSpec
import com.crow.module_mine.ui.compose.RegisterRoute
import com.crow.module_mine.ui.compose.RegisterRouteSpec
import com.crow.module_main.ui.compose.image.ImageScreen
import com.crow.module_main.ui.viewmodel.ImageViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_anime.R as animeR
import com.crow.module_book.R as bookR
import com.crow.module_bookshelf.R as bookshelfR
import com.crow.module_home.R as homeR
import com.crow.module_main.R as mainR
import com.crow.module_mine.R as mineR

/**
 * 外壳动画时长。
 *
 * 底栏/侧栏的收放与页面进出必须用同一个值，否则会看到「底栏先消失、新页面随后才出现」，
 * 返回时又反过来。220ms 与 Material3 默认的标签切换节奏接近，不拖沓。
 */
private const val ChromeDuration = 260

// 页面转场的时长与幅度：
// 进入 400ms（延迟到旧页淡出结束）、退出 200ms、位移 1/16 屏宽。
// 幅度刻意小：整屏横扫在详情页进出时太吵。
private const val NavEnterDuration = 260
private const val NavExitDuration = 140
private const val NavSlideFraction = 16

/**
 * 一级页面在导航栏里的下标；-1 表示不是一级页面（详情、搜索等）。
 *
 * 底栏是横排、侧栏是竖排，所以「下一个页面在哪个方向」要按下标差判断：
 * 横排时往右切就从右侧来，竖排时往下切就从下方来。
 */
private fun topLevelIndex(route: String?): Int =
    topLevelDestinations.indexOfFirst { it.route == route }

/** 一级页面的路由。NavHost 的 route 本来就是字符串，多一层密封类没有收益 */
private object AppRoute {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val BOOKSHELF = "bookshelf"
    const val ANIME = "anime"

    /** 发现页的轻小说那一半：抽屉入口直接推这一页，不再像旧实现那样先切 Tab 再翻面 */

    // 抽屉里的目的地
    const val MINE = MineRouteSpec.BASE
    const val HISTORY = HISTORY_BASE
    const val SETTINGS = SettingsRouteNav.BASE
    const val DOWNLOAD = DOWNLOAD_BASE
    const val LOGIN = LoginRouteSpec.BASE
    const val REGISTER = RegisterRouteSpec.BASE

    // 首页推荐「更多」页
    const val RECOMMEND = "recommend"

    // 首页入口推入的目的地。搜索页按内容类型各开一个「标签页」：
    // 从首页进漫画搜索、从轻小说页进轻小说搜索、从番剧页进番剧搜索，落在各自的 Tab 上
    const val SEARCH = "search"
    const val ARG_SEARCH_TAB = "tab"
    const val SEARCH_PATTERN = "$SEARCH?$ARG_SEARCH_TAB={$ARG_SEARCH_TAB}"
    const val SEARCH_TAB_COMIC = "comic"
    const val SEARCH_TAB_NOVEL = "novel"
    const val SEARCH_TAB_ANIME = "anime"

    /** 拼搜索页目的地；tab 是上面三个常量之一 */
    fun searchRoute(tab: String) = "$SEARCH?$ARG_SEARCH_TAB=$tab"

    // 详情目的地按漫画 / 轻小说拆开：两者渲染的 Route 不同，route 里带上类型避免歧义。
    // 建图用的 *_PATTERN 必须带 {占位} 段：只声明 navArgument 而不给占位，建图即抛
    // IllegalArgumentException（实机 2026-11-13 启动即崩），所以拼真值用 base、建图用 pattern
    const val COMIC_DETAIL = "detail/comic"
    // 离线开关走查询参数：下载管理里点卡片时详情页应当只读本地缓存、不再联网，
    // 而联网入口（书架/发现/搜索）不带它。写成第 3 个路径段会让两种入口的 route 形状不同，
    // 查询参数带默认值就能共用同一个目的地
    const val ARG_OFFLINE = "offline"
    const val COMIC_DETAIL_PATTERN = "$COMIC_DETAIL/{pathword}/{name}?$ARG_OFFLINE={$ARG_OFFLINE}"
    const val CATEGORY_COMIC = "category/comic"
    const val CATEGORY_NOVEL = "category/novel"
    const val CATEGORY_NOVEL_PATTERN = "$CATEGORY_NOVEL?theme={theme}&title={title}"
    const val CATEGORY_COMIC_PATTERN = "$CATEGORY_COMIC?theme={theme}&title={title}"
    // 番剧分类结果页：与两个漫画/小说分类页同构，参数同样是 theme + title
    const val ANIME_CATEGORY = "category/anime"
    const val ANIME_CATEGORY_PATTERN = "$ANIME_CATEGORY?theme={theme}&title={title}"
    const val ARG_THEME = "theme"
    const val ARG_TITLE = "title"

    const val NOVEL_DOWNLOAD = "download/novel"
    const val NOVEL_DOWNLOAD_PATTERN = "$NOVEL_DOWNLOAD/{pathword}/{name}"
    const val NOVEL_DETAIL = "detail/novel"
    const val NOVEL_DETAIL_PATTERN = "$NOVEL_DETAIL/{pathword}/{name}"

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

private val topLevelDestinations = listOf(
    TopLevelDestination(AppRoute.HOME, homeR.string.home_homepage, mainR.drawable.main_ic_home_24dp),
    TopLevelDestination(AppRoute.DISCOVER, homeR.string.home_browse, mainR.drawable.main_ic_discover_24dp),
    TopLevelDestination(AppRoute.BOOKSHELF, bookshelfR.string.bookshelf_name, mainR.drawable.main_ic_bookshelf_24dp),
)

/** 抽屉项：登录态不同，条目不同（与旧 MainFragment.initAdapter 的两种列表一致） */
private class DrawerDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
)

private fun drawerDestinations(loggedIn: Boolean): List<DrawerDestination> {
    val common = listOf(
        DrawerDestination(AppRoute.DOWNLOAD, mineR.string.mine_download, mangaR.drawable.base_ic_download_24dp),
        DrawerDestination(AppRoute.HISTORY, mainR.string.main_history, mineR.drawable.mine_ic_history_24dp),
        DrawerDestination(AppRoute.SETTINGS, homeR.string.home_settings, mangaR.drawable.mangax_ic_setting_24dp),
    )
    return if (loggedIn) {
        listOf(DrawerDestination(AppRoute.MINE, mineR.string.mine_info, mangaR.drawable.mangax_ic_user_24dp)) + common
    } else {
        listOf(
            DrawerDestination(AppRoute.LOGIN, mineR.string.mine_login, mineR.drawable.mine_ic_login_24dp),
            DrawerDestination(AppRoute.REGISTER, mineR.string.mine_reg, mineR.drawable.mine_ic_reg_24dp),
        ) + common
    }
}

/**
 * 应用外壳。
 *
 * 对应原来的 [com.crow.cutmangax.ui.fragment.MainFragment]：抽屉 + 一级导航 + NavHost。
 * 这里整棵都是 Compose，根节点由 MainActivity 直接 setContent 提供 —— Activity 的
 * contentView 就是 ComposeView，没有 View 父容器按 UNSPECIFIED 测量它，
 * 所以不会重演 `Size(2147483647 x 224)` 那次崩溃（那次是外壳 ComposeView 嵌在 View 容器里）。
 *
 * 导航形态沿用旧实现的分档：窗口宽度 >= 600dp 用侧边 NavigationRail，否则用底部 NavigationBar，
 * 两者共用同一份一级目的地列表。
 *
 * 施工说明第 1 步只接了首页，其余目的地是占位 Composable；详情 / 搜索等页面在后续步骤逐个迁入。
 */
/** 侧栏图标按钮的尺寸：顶部/底部留白都以它为单位 */
private val RAIL_ICON = 24.dp

@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val useRail = rememberWindowSizeClass().isWidthAtLeastMedium
    val context = LocalContext.current

    // 全局 VM 挂在 BaseViewModelStore 上：MainActivity 的 mMangaXVm 用的是同一个 store，
    // 这里必须取同一份实例，否则公告 / 更新这类事件各发各的，Activity 收不到。
    val mangaXVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)
    val account by mangaXVm.mAccount.collectAsState()
    val avatar = rememberAvatar(account?.mIcon)

    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

    // 登录 / 退出登录改的是 DataStore，MangaXViewModel 的 mAccount 不会自动更新：
    // 回到一级页面（登录页 pop 回来）时重新读一次，顶栏头像与书架登录态才会立刻变。
    LaunchedEffect(currentRoute) {
        // 任何页面切换都重读一次账号：登录 / 退出登录只写 DataStore，
        // 不重读这里的话头像与书架登录态要等到下次进"个人信息"才更新
        mangaXVm.reloadAccount()
    }
    // 首页顶栏按钮直接开抽屉；Service 等其它来源通过事件总线请求
    LaunchedEffect(mangaXVm) {
        mangaXVm.mEvent.collect { event ->
            if (event.first == MangaXEvent.OPEN_DRAWER) drawerState.open()
        }
    }

    // 抽屉开着时返回键先关抽屉；NavHost 的返回回调在目的地内部注册，优先级更高，
    // 所以这里只在抽屉打开时生效。
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }

    // 发现页的轻小说那一半挂在 discover/ 下，底栏「漫画」项要跟着保持选中
    fun isTopLevelSelected(route: String): Boolean =
        currentRoute == route || currentRoute?.startsWith("$route/") == true

    // 搜索 / 详情等二级目的地全屏显示，底栏与侧栏只在一级页面出现
    val showChrome = topLevelDestinations.any { it.route == currentRoute }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                avatar = avatar,
                loggedIn = account != null,
                onItemClick = { route ->
                    scope.launch { drawerState.close() }
                    if (topLevelDestinations.any { it.route == route }) {
                        navController.navigateTopLevel(route)
                    } else {
                        navController.navigate(route)
                    }
                },
            )
        },
    ) {
        Scaffold(
            containerColor = MangaXThemeDefaults.pageBackground,
            // 内容铺满整屏（沉浸式）。之前把 systemBars ∪ displayCutout 整体让给内容，
            // 结果四周都缩进一圈：横屏时左右与底部各留一条底色，看起来像没贴合屏幕。
            // 现在内边距按组件各自处理：底栏 / 侧栏用 Material 自带 insets，
            // 页面顶栏仍由外层在 NavHost 上让出状态栏高度（各页顶栏都把内边距交给了外壳）。
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                // 底栏的出现/消失与页面切换用同一段时长，否则会看到「底栏先没了、新页面随后才来」。
                // 隐藏时不占高度（AnimatedVisibility 折叠），内容区跟着同一帧长高，观感是同时的。
                AnimatedVisibility(
                    visible = !useRail && showChrome,
                    enter = fadeIn(tween(ChromeDuration)) + expandVertically(tween(ChromeDuration)),
                    exit = fadeOut(tween(ChromeDuration)) + shrinkVertically(tween(ChromeDuration)),
                ) {
                    NavigationBar(containerColor = MangaXThemeDefaults.navigationContainer) {
                        topLevelDestinations.forEach { destination ->
                            val selected = isTopLevelSelected(destination.route)
                            // 图标与文字的颜色也走同一段时长：底栏选中态不是瞬间跳变，
                            // 与页面滑入同时开始、同时结束
                            val tint by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(ChromeDuration),
                                label = "navTint",
                            )
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navController.navigateTopLevel(destination.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = stringResource(destination.labelRes),
                                        tint = tint,
                                    )
                                },
                                // 只在当前页显示文字：Material3 的 NavigationBarItem 没有 labelBehavior，
                                // 用 AnimatedVisibility 自己做，进出与底栏同款淡入+展开
                                label = {
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = fadeIn(tween(ChromeDuration)) + expandVertically(tween(ChromeDuration)),
                                        exit = fadeOut(tween(ChromeDuration)) + shrinkVertically(tween(ChromeDuration)),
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
            // 只取底栏高度：左右与底部到屏幕边缘的内容要能看见（列表滚到手势条下面），
            // 这正是沉浸式外壳与旧 View 外壳在观感上的差别
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                // 侧栏与底栏同理：与页面切换同时滑出/滑入，不做「先消失」的突变
                AnimatedVisibility(
                    // 宽屏侧栏常驻：它的显隐会改变内容区宽度，网格重排后列表位置就丢了（只在宽屏复现）
                    // 侧栏与底栏一致：非一级页面隐藏。宽度变化导致的列表位置漂移由 StabilizeGridScrollOnResize 兜住
                    visible = useRail && showChrome,
                    enter = fadeIn(tween(ChromeDuration)) + expandHorizontally(tween(ChromeDuration)),
                    exit = fadeOut(tween(ChromeDuration)) + shrinkHorizontally(tween(ChromeDuration)),
                ) {
                    NavigationRail(
                        containerColor = MangaXThemeDefaults.navigationContainer,
                        // 顶部：先让出一个图标的高度（侧栏贴屏幕顶，不加就会压到状态栏），
                        // 再放搜索，下面空半个图标与导航项隔开
                        header = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + RAIL_ICON))
                                IconButton(onClick = { navController.navigate(AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC)) }) {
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
                            val selected = isTopLevelSelected(destination.route)
                            val tint by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(ChromeDuration),
                                label = "railTint",
                            )
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navController.navigateTopLevel(destination.route) },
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
                        // 底部：设置单独放在最下面，下面留一个图标的高度
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { navController.navigate(AppRoute.SETTINGS) }) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(homeR.string.home_settings),
                            )
                        }
                        Spacer(Modifier.height(RAIL_ICON))
                    }
                }
                NavHost(
                    navController = navController,
                    startDestination = startRoute(),
                    // 只让出顶部状态栏：各页顶栏都写成 WindowInsets(0,0,0,0)，内边距一律由外壳给，
                    // 外壳不给就会顶到状态栏/挖孔下面；左右与底部不再补内边距，内容贴住屏幕边缘
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)),
                    // 转场：新页滑入约 1/16 屏宽 + 淡入，
                    // 旧页往反方向滑出同一幅度后淡出；进入动画延迟到旧页淡出结束，避免两页同时移动发糊。
                    // 一级页面之间按导航栏形态定方向：底栏横排时左右滑（往右切从右侧来），
                    // 侧栏竖排时上下滑（往下切从下方来）——方向必须和导航项在屏幕上的排布一致。
                    enterTransition = {
                        val from = topLevelIndex(initialState.destination.route)
                        val to = topLevelIndex(targetState.destination.route)
                        val topLevelSwitch = from >= 0 && to >= 0 && from != to
                        val dir = if (topLevelSwitch && to < from) -1 else 1
                        val enterSpec = tween<IntOffset>(NavEnterDuration, delayMillis = NavExitDuration, easing = LinearOutSlowInEasing)
                        val fade = fadeIn(tween(NavEnterDuration, delayMillis = NavExitDuration, easing = LinearOutSlowInEasing))
                        when {
                            topLevelSwitch && useRail ->
                                slideInVertically(enterSpec) { dir * it / 3 } + fade
                            topLevelSwitch ->
                                slideInHorizontally(enterSpec) { dir * it / 3 } + fade
                            else ->
                                slideInHorizontally(enterSpec) { it / NavSlideFraction } + fade
                        }
                    },
                    exitTransition = {
                        val from = topLevelIndex(initialState.destination.route)
                        val to = topLevelIndex(targetState.destination.route)
                        val topLevelSwitch = from >= 0 && to >= 0 && from != to
                        val dir = if (topLevelSwitch && to < from) -1 else 1
                        val exitSpec = tween<IntOffset>(NavExitDuration, easing = FastOutLinearInEasing)
                        val fade = fadeOut(tween(NavExitDuration, easing = FastOutLinearInEasing))
                        when {
                            topLevelSwitch && useRail ->
                                slideOutVertically(exitSpec) { -dir * it / 3 } + fade
                            topLevelSwitch ->
                                slideOutHorizontally(exitSpec) { -dir * it / 3 } + fade
                            else ->
                                slideOutHorizontally(exitSpec) { -it / NavSlideFraction } + fade
                        }
                    },
                    // 返回：一级页面之间也按导航栏方向滑（底栏横排左右、侧栏竖排上下），
                    // 其余情况按返回处理：上一页从左侧滑回来，当前页往右滑出
                    popEnterTransition = {
                        val from = topLevelIndex(initialState.destination.route)
                        val to = topLevelIndex(targetState.destination.route)
                        val topLevelSwitch = from >= 0 && to >= 0 && from != to
                        val dir = if (topLevelSwitch && to < from) -1 else 1
                        val enterSpec = tween<IntOffset>(NavEnterDuration, delayMillis = NavExitDuration, easing = LinearOutSlowInEasing)
                        val fade = fadeIn(tween(NavEnterDuration, delayMillis = NavExitDuration, easing = LinearOutSlowInEasing))
                        when {
                            topLevelSwitch && useRail -> slideInVertically(enterSpec) { dir * it / 3 } + fade
                            topLevelSwitch -> slideInHorizontally(enterSpec) { dir * it / 3 } + fade
                            else -> slideInHorizontally(enterSpec) { -(it / NavSlideFraction) } + fade
                        }
                    },
                    popExitTransition = {
                        val from = topLevelIndex(initialState.destination.route)
                        val to = topLevelIndex(targetState.destination.route)
                        val topLevelSwitch = from >= 0 && to >= 0 && from != to
                        val dir = if (topLevelSwitch && to < from) -1 else 1
                        val exitSpec = tween<IntOffset>(NavExitDuration, easing = FastOutLinearInEasing)
                        val fade = fadeOut(tween(NavExitDuration, easing = FastOutLinearInEasing))
                        when {
                            topLevelSwitch && useRail -> slideOutVertically(exitSpec) { -dir * it / 3 } + fade
                            topLevelSwitch -> slideOutHorizontally(exitSpec) { -dir * it / 3 } + fade
                            else -> slideOutHorizontally(exitSpec) { it / NavSlideFraction } + fade
                        }
                    },
                ) {
                    composable(AppRoute.HOME) {
                        HomeRoute(
                            avatar = avatar,
                            loggedIn = account != null,
                            onOpenDrawer = openDrawer,
                            onOpenSettings = { navController.navigate(AppRoute.SETTINGS) },
                            onNotice = { mangaXVm.sendEvent(MangaXEvent.APP_NOTICE_DIALOG) },
                            onOpenSearch = { navController.navigate(AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC)) },
                            // 首页推荐「更多」：进独立的推荐列表页，和首页横滑共用同一份累积数据
                            onOpenRecommend = { navController.navigate(AppRoute.RECOMMEND) },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                            // 专题页需要首帧就显示标题/日期，所以整条 Topices 编码进路由，不只传 pathword
                            onTopic = { topic -> navController.navigate(buildTopic(topic)) },
                        )
                    }
                    composable(AppRoute.DISCOVER) {
                        // 浏览页：漫画与轻小说合成一页，用顶部分段切换
                        BrowseRoute(
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                            },
                            onOpenSearch = {
                                navController.navigate(AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC))
                            },
                            // 番剧 tab：内容由 module_anime 提供（两个模块互不依赖）
                            animePane = {
                                AnimeBrowsePane(
                                    onAnimeInfo = { pathword, animeName ->
                                        navController.navigate(buildAnimeDetail(pathword, animeName))
                                    },
                                )
                            },
                        )
                    }
                    composable(AppRoute.BOOKSHELF) {
                        BookshelfRoute(
                            onSearch = { navController.navigate(AppRoute.searchRoute(AppRoute.SEARCH_TAB_COMIC)) },
                            // 顶栏头像按钮与主页同款，点击仍开侧滑栏
                            avatar = avatar,
                            onOpenDrawer = openDrawer,
                            onOpenSettings = { navController.navigate(AppRoute.SETTINGS) },
                            onOpenDownload = { navController.navigate(AppRoute.DOWNLOAD) },
                            onOpenHistory = { navController.navigate(AppRoute.HISTORY) },
                            // 登录态用账号对象判断：token 可能残留，不能只看它
                            isLoggedIn = account != null,
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                            },
                        )
                    }
                    composable(MineRouteSpec.BASE) {
                        MineRoute(onBack = { navController.popBackStack() })
                    }
                    composable(LoginRouteSpec.BASE) {
                        LoginRoute(
                            onBack = { navController.popBackStack() },
                            // 登录页底部「注册」直接换成注册页：两个目的地互相能到，返回仍是一层层退
                            onRegistered = { navController.navigate(RegisterRouteSpec.BASE) },
                        )
                    }
                    composable(RegisterRouteSpec.BASE) {
                        RegisterRoute(
                            onBack = { navController.popBackStack() },
                            onLogin = { navController.navigate(LoginRouteSpec.BASE) },
                        )
                    }
                    composable(HISTORY_BASE) {
                        HistoryRoute(
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                            },
                            onLogin = { navController.navigate(AppRoute.LOGIN) },
                        )
                    }
                    composable(SettingsRouteNav.BASE) {
                        SettingsRoute(
                            onBack = { navController.popBackStack() },
                            // 关于 / 版本历史在设置里是独立页面（宽屏也是整页推入），所以走顶层目的地
                            onOpenAbout = { navController.navigate(AboutRouteNav.BASE) },
                            onOpenUpdateHistory = { navController.navigate(UpdateHistoryRouteNav.BASE) },
                        )
                    }
                    composable(AboutRouteNav.BASE) {
                        AboutRoute(onBack = { navController.popBackStack() })
                    }
                    composable(UpdateHistoryRouteNav.BASE) {
                        UpdateHistoryRoute(onBack = { navController.popBackStack() })
                    }
                    composable(StyleableRouteNav.BASE) {
                        StyleableRoute(onBack = { navController.popBackStack() })
                    }
                    composable(DOWNLOAD_BASE) {
                        DownloadManagerRoute(
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword, offlineOnly ->
                                // offlineOnly：本机已有缓存时详情页不联网，断网也能看到目录
                                navController.navigateDetail(
                                    pathword = pathword,
                                    name = name,
                                    isNovel = false,
                                    offline = offlineOnly,
                                )
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                            },
                            onNovelVolume = { novelName, novelPathword, volumeId ->
                                // 小说卷已缓存：直接进阅读器（阅读器走本地文本），断网也能读
                                openNovelReader(context, novelPathword, volumeId, novelName)
                            },
                        )
                    }
                    composable(
                        route = ComicDownloadRouteNav.PATTERN,
                        arguments = listOf(
                            navArgument(ComicDownloadRouteNav.ARG_DOWNLOAD) { type = NavType.StringType },
                            navArgument(ComicDownloadRouteNav.ARG_BOOK_UUID) { type = NavType.StringType },
                            navArgument(ComicDownloadRouteNav.ARG_BOOK_NAME) { type = NavType.StringType },
                            navArgument(ComicDownloadRouteNav.ARG_PATH_WORD) { type = NavType.StringType },
                        ),
                    ) { entry ->
                        // 路由段 Navigation 已解码一次，这里直接取字符串
                        ComicDownloadRoute(
                            downloadJson = entry.arguments?.getString(ComicDownloadRouteNav.ARG_DOWNLOAD).orEmpty(),
                            bookUuid = entry.arguments?.getString(ComicDownloadRouteNav.ARG_BOOK_UUID).orEmpty(),
                            bookName = entry.arguments?.getString(ComicDownloadRouteNav.ARG_BOOK_NAME).orEmpty(),
                            pathword = entry.arguments?.getString(ComicDownloadRouteNav.ARG_PATH_WORD).orEmpty(),
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = TOPIC_PATTERN,
                        arguments = listOf(navArgument(ARG_TOPIC) { type = NavType.StringType }),
                    ) { entry ->
                        TopicRoute(
                            topicJson = entry.arguments?.getString(ARG_TOPIC).orEmpty(),
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                        )
                    }
                    composable(
                        route = ANIME_DETAIL_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                            navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                        ),
                    ) { entry ->
                        AnimeInfoRoute(
                            pathword = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                            name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                            onBack = { navController.popBackStack() },
                            onCoverPreview = { imageUrl, name ->
                                navController.navigateImagePreview(imageUrl, name)
                            },
                            onTagClick = { tagName, tagPathword ->
                                // 与漫画 / 轻小说详情页一致：钻取到独立分类结果页，返回仍回到详情
                                navController.navigate(
                                    "${AppRoute.ANIME_CATEGORY}?${AppRoute.ARG_THEME}=$tagPathword" +
                                        "&${AppRoute.ARG_TITLE}=${Uri.encode(tagName)}"
                                )
                            },
                        )
                    }
                    composable(
                        route = AppRoute.ANIME_CATEGORY_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_THEME) { type = NavType.StringType; defaultValue = "" },
                            navArgument(AppRoute.ARG_TITLE) { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        AnimeCategoryRoute(
                            title = entry.arguments?.getString(AppRoute.ARG_TITLE).orEmpty(),
                            theme = entry.arguments?.getString(AppRoute.ARG_THEME).orEmpty(),
                            onBack = { navController.popBackStack() },
                            onAnimeInfo = { pathword, name ->
                                // 从分类页进详情：保持分类页在返回栈里，返回直接回到列表
                                navController.navigate(buildAnimeDetail(pathword, name))
                            },
                        )
                    }
                    composable(AppRoute.RECOMMEND) {
                        RecommendRoute(
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                        )
                    }
                    composable(
                        route = AppRoute.SEARCH_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_SEARCH_TAB) {
                                type = NavType.StringType
                                defaultValue = AppRoute.SEARCH_TAB_COMIC
                            },
                        ),
                    ) { entry ->
                        val initialTab = when (entry.arguments?.getString(AppRoute.ARG_SEARCH_TAB)) {
                            AppRoute.SEARCH_TAB_NOVEL -> 1
                            AppRoute.SEARCH_TAB_ANIME -> 2
                            else -> 0
                        }
                        SearchRoute(
                            initialTab = initialTab,
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = false)
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetail(pathword = pathword, name = name, isNovel = true)
                            },
                            onAnimeInfo = { name, pathword ->
                                navController.navigate(buildAnimeDetail(pathword, name))
                            },
                        )
                    }
                    composable(
                        route = AppRoute.COMIC_DETAIL_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                            navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                            navArgument(AppRoute.ARG_OFFLINE) {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                        ),
                    ) { entry ->
                        ComicInfoRoute(
                            pathword = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                            name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                            offlineOnly = entry.arguments?.getBoolean(AppRoute.ARG_OFFLINE) ?: false,
                            onNavigateDownload = { download, bookUuid, bookName, pathword ->
                                // 分组表拆不成标量参数，整条 Download 编码进路由（拼装规则在路由常量里）
                                navController.navigate(
                                    ComicDownloadRouteNav.build(download, bookUuid, bookName, pathword)
                                )
                            },
                            onCoverPreview = { imageUrl, name ->
                                navController.navigateImagePreview(imageUrl, name)
                            },
                            onTagClick = { tagName, tagPathword ->
                                // tag 钻取：进独立的分类结果页，返回仍回到详情
                                navController.navigate(
                                    "${AppRoute.CATEGORY_COMIC}?${AppRoute.ARG_THEME}=$tagPathword" +
                                        "&${AppRoute.ARG_TITLE}=${Uri.encode(tagName)}"
                                )
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = AppRoute.CATEGORY_COMIC_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_THEME) { type = NavType.StringType; defaultValue = "" },
                            navArgument(AppRoute.ARG_TITLE) { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        CategoryRoute(
                            title = entry.arguments?.getString(AppRoute.ARG_TITLE).orEmpty(),
                            theme = entry.arguments?.getString(AppRoute.ARG_THEME).orEmpty(),
                            initialOrdering = "-datetime_updated",
                            isNovel = false,
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = false)
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = true)
                            },
                        )
                    }
                    composable(
                        route = AppRoute.CATEGORY_NOVEL_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_THEME) { type = NavType.StringType; defaultValue = "" },
                            navArgument(AppRoute.ARG_TITLE) { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        CategoryRoute(
                            title = entry.arguments?.getString(AppRoute.ARG_TITLE).orEmpty(),
                            theme = entry.arguments?.getString(AppRoute.ARG_THEME).orEmpty(),
                            initialOrdering = "-datetime_updated",
                            isNovel = true,
                            onBack = { navController.popBackStack() },
                            onComicInfo = { name, pathword ->
                                navController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = false)
                            },
                            onNovelInfo = { name, pathword ->
                                navController.navigateDetailKeepingBackStack(pathword = pathword, name = name, isNovel = true)
                            },
                        )
                    }
                    composable(
                        route = AppRoute.NOVEL_DOWNLOAD_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                            navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                        ),
                    ) { entry ->
                        NovelDownloadRoute(
                            pathword = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                            name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                            onOpenVolume = { novelPathword, volumeId, novelName ->
                                openNovelReader(context, novelPathword, volumeId, novelName)
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = AppRoute.NOVEL_DETAIL_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_PATHWORD) { type = NavType.StringType },
                            navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                        ),
                    ) { entry ->
                        NovelInfoRoute(
                            pathword = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty(),
                            name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                            onNavigateDownload = {
                                // 这里没有 pathword/name 局部变量，从当前返回栈条目里取
                                val novelPathword = entry.arguments?.getString(AppRoute.ARG_PATHWORD).orEmpty()
                                val novelName = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty()
                                navController.navigate(
                                    "${AppRoute.NOVEL_DOWNLOAD}/$novelPathword/${Uri.encode(novelName)}"
                                )
                            },
                            onCoverPreview = { imageUrl, name ->
                                navController.navigateImagePreview(imageUrl, name)
                            },

                            onTagClick = { tagName, tagPathword ->
                                // 小说 tag 钻取：与漫画同一套分类页，类型为小说
                                navController.navigate(
                                    "${AppRoute.CATEGORY_NOVEL}?${AppRoute.ARG_THEME}=$tagPathword" +
                                        "&${AppRoute.ARG_TITLE}=${Uri.encode(tagName)}"
                                )
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = AppRoute.IMAGE_PREVIEW_PATTERN,
                        arguments = listOf(
                            navArgument(AppRoute.ARG_IMAGE_URL) { type = NavType.StringType },
                            navArgument(AppRoute.ARG_NAME) { type = NavType.StringType },
                        ),
                    ) { entry ->
                        ImagePreviewHost(
                            imageUrl = entry.arguments?.getString(AppRoute.ARG_IMAGE_URL).orEmpty(),
                            name = entry.arguments?.getString(AppRoute.ARG_NAME).orEmpty(),
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 顶部一级目的地：切换时保留各页状态（saveState / restoreState），
 * 并且只保留一份起始页在返回栈里，避免反复切 Tab 把返回栈堆满。
 */
private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * 推入详情页。isNovel 决定走漫画还是轻小说 Route：两者的页面状态与请求流完全不同，
 * 共用一个目的地反而要在内部再分叉。
 *
 * @param offline 漫画详情才有：下载管理点卡片时传 true，页面只读本地缓存
 */
private fun NavHostController.navigateDetail(
    pathword: String,
    name: String,
    isNovel: Boolean,
    offline: Boolean = false,
) {
    // popUpTo 必须用建图时的 pattern（目的地的 route 就是 pattern 本身）；
    // 拼真值导航用 base 前缀，pathword 与编码后的书名恰好填进两个占位段
    val (base, pattern) = if (isNovel) {
        AppRoute.NOVEL_DETAIL to AppRoute.NOVEL_DETAIL_PATTERN
    } else {
        AppRoute.COMIC_DETAIL to AppRoute.COMIC_DETAIL_PATTERN
    }
    // 漫画详情的目的地声明了 offline 查询参数；小说详情没有这个参数，带上去也匹配不到
    val path = if (isNovel) {
        "$base/$pathword/${Uri.encode(name)}"
    } else {
        "$base/$pathword/${Uri.encode(name)}?${AppRoute.ARG_OFFLINE}=$offline"
    }
    navigate(path) {
        // 上一个详情页不必保留在返回栈：旧实现 navigateUp 也只回列表页
        popUpTo(pattern) { saveState = false }
    }
}

/**
 * 推入详情页但**不清理返回栈**。
 *
 * 用于 tag 钻取链路：详情 → tag 分类页 → 详情 → tag 分类页 …
 * 每一层都要能逐级返回。[navigateDetail] 里的 `popUpTo(pattern)` 会把栈里上一个详情页
 * 之上的分类页一起弹掉（返回时直接跳回上一本书），所以钻取入口必须走这个版本。
 */
private fun NavHostController.navigateDetailKeepingBackStack(
    pathword: String,
    name: String,
    isNovel: Boolean,
) {
    val base = if (isNovel) AppRoute.NOVEL_DETAIL else AppRoute.COMIC_DETAIL
    val path = if (isNovel) {
        "$base/$pathword/${Uri.encode(name)}"
    } else {
        "$base/$pathword/${Uri.encode(name)}?${AppRoute.ARG_OFFLINE}=false"
    }
    navigate(path)
}
/** 直接打开轻小说阅读器：已缓存的卷在阅读器里会走本地文本，断网也能读 */
private fun openNovelReader(context: android.content.Context, pathword: String, volumeId: String, name: String) {
    context.startActivity(
        Intent(context, com.crow.module_book.ui.activity.NovelReaderActivity::class.java).apply {
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_PATH_WORD, pathword)
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_BOOK_NAME, name)
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_VOLUME_ID, volumeId)
            putExtra(com.crow.module_book.ui.activity.NovelReaderActivity.EXTRA_CHAPTER_INDEX, 0)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}
/** 推入封面全屏预览页。图片地址可能带查询参数，与书名一并走 URL 编码 */
private fun NavHostController.navigateImagePreview(imageUrl: String, name: String) {
    navigate("${AppRoute.IMAGE_PREVIEW}/${Uri.encode(imageUrl)}/${Uri.encode(name)}")
}

/** 抽屉：头像 + 按登录态变化的菜单项 */
@Composable
private fun AppDrawer(
    avatar: Drawable?,
    loggedIn: Boolean,
    onItemClick: (String) -> Unit,
) {
    ModalDrawerSheet {
        Column(Modifier.fillMaxHeight()) {
            Spacer(Modifier.height(20.dp))
            AndroidView(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .size(76.dp)
                    .clip(CircleShape),
                factory = { context ->
                    ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                },
                update = { imageView -> imageView.setImageDrawable(avatar) },
            )
            Spacer(Modifier.height(20.dp))
            drawerDestinations(loggedIn).forEach { destination ->
                NavigationDrawerItem(
                    label = {
                        Text(
                            text = stringResource(destination.labelRes),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    icon = { Icon(painter = painterResource(destination.iconRes), contentDescription = null) },
                    selected = false,
                    onClick = { onItemClick(destination.route) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

/**
 * 抽屉头像。
 *
 * 头像走 Coil 解码成 Drawable（要圆角裁剪与尺寸压缩），Compose 侧没有等价同步入口，
 * 所以用 AndroidView 承载 ImageView，与首页顶栏头像的做法一致。
 */
@Composable
private fun rememberAvatar(icon: String?): Drawable? {
    val context = LocalContext.current
    var avatar by remember { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(icon) {
        // 退出登录后 icon 为空：必须清掉旧头像，否则顶栏还显示上一个账号的头像
        if (icon.isNullOrBlank()) {
            avatar = null
            return@LaunchedEffect
        }
        loadIcon(icon, context.resources.getDimension(baseR.dimen.base_dp76)) { drawable -> avatar = drawable }
    }
    return avatar
}

/** 用户设置的初始页面对应的一级路由 */
private fun startRoute(): String = when (MangaXPreferencesConfig.mStartPage) {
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
private fun ImagePreviewHost(imageUrl: String, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val imageVm: ImageViewModel = koinViewModel()
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    // 「原图」开关与代理改写在进页面时取一次，与 Fragment 版 lazy 语义一致
    val finalUrl = remember(imageUrl) {
        val url = if (MangaXPreferencesConfig.mCoverOriginal) {
            MangaXCoilViewHolder.getOriginalCover(imageUrl)
        } else {
            imageUrl
        }
        getImageUrlByProxy(url)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.all { it.value }) {
            scope.launch {
                val current = bitmap ?: return@launch
                imageVm.saveBitmapToDCIM(current, name).collect { state ->
                    state.second
                        .doOnLoading { isSaving = true }
                        .doOnSuccess {
                            isSaving = false
                            toast("图片已保存至：${state.first}", false)
                        }
                        .doOnError { _, _ ->
                            isSaving = false
                            toast(context.getString(mainR.string.main_save_failure))
                        }
                }
            }
        } else {
            toast(context.getString(mainR.string.main_permission_tips))
            // 勾了"不再询问"之后系统不会再弹框，只能引导去应用详情页手动开
            if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE) == false ||
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE) == false
            ) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).also {
                        it.data = Uri.parse("package:${context.packageName}")
                    }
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
            onBack = onBack,
            onSave = {
                if (finalUrl.isNotEmpty() && name.isNotEmpty()) {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
                    )
                }
            },
            onImageLoaded = { decoded -> bitmap = decoded },
        )
    }
}
