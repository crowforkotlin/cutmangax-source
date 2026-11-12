package com.crow.cutmangax.ui.compose

import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.cutmangax.R
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.tools.extensions.rememberWindowSizeClass
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_anime.ui.compose.AnimeRoute
import com.crow.module_bookshelf.ui.compose.BookshelfRoute
import com.crow.module_discover.ui.compose.DiscoverComicRoute
import com.crow.module_discover.ui.compose.DiscoverNovelRoute
import com.crow.module_home.ui.compose.HomeRoute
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

/** 一级页面的路由。NavHost 的 route 本来就是字符串，多一层密封类没有收益 */
private object AppRoute {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val BOOKSHELF = "bookshelf"
    const val ANIME = "anime"

    /** 发现页的轻小说那一半：抽屉入口直接推这一页，不再像旧实现那样先切 Tab 再翻面 */
    const val DISCOVER_NOVEL = "discover/novel"

    // 抽屉里的目的地
    const val MINE = "mine"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val DOWNLOAD = "download"
    const val LOGIN = "login"
    const val REGISTER = "register"

    // 首页入口推入的目的地
    const val SEARCH = "search"
    const val DETAIL = "detail"
}

/** 一级导航项：底栏与侧栏共用 */
private class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(AppRoute.HOME, homeR.string.home_homepage, mainR.drawable.main_ic_home_24dp),
    TopLevelDestination(AppRoute.DISCOVER, homeR.string.home_comic, mainR.drawable.main_ic_discover_24dp),
    TopLevelDestination(AppRoute.BOOKSHELF, bookshelfR.string.bookshelf_name, mainR.drawable.main_ic_bookshelf_24dp),
    TopLevelDestination(AppRoute.ANIME, animeR.string.anime_name, mainR.drawable.main_ic_anime_24dp),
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
        DrawerDestination(AppRoute.DISCOVER_NOVEL, bookR.string.book_novel_section, mangaR.drawable.mangax_ic_user_24dp),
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
@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val useRail = rememberWindowSizeClass().isWidthAtLeastMedium

    // 全局 VM 挂在 BaseViewModelStore 上：MainActivity 的 mMangaXVm 用的是同一个 store，
    // 这里必须取同一份实例，否则公告 / 更新这类事件各发各的，Activity 收不到。
    val mangaXVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)
    val account by mangaXVm.mAccount.collectAsState()
    val avatar = rememberAvatar(account?.mIcon)

    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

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
            // 横屏时挖孔可能在左右两侧：和旧外壳一致，把 displayCutout 并入内容内边距，
            // 否则内容会被挖孔挡住
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MangaXThemeDefaults.navigationContainer) {
                        topLevelDestinations.forEach { destination ->
                            NavigationBarItem(
                                selected = isTopLevelSelected(destination.route),
                                onClick = { navController.navigateTopLevel(destination.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = stringResource(destination.labelRes),
                                    )
                                },
                                label = { Text(stringResource(destination.labelRes)) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(containerColor = MangaXThemeDefaults.navigationContainer) {
                        topLevelDestinations.forEach { destination ->
                            NavigationRailItem(
                                selected = isTopLevelSelected(destination.route),
                                onClick = { navController.navigateTopLevel(destination.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = stringResource(destination.labelRes),
                                    )
                                },
                                label = { Text(stringResource(destination.labelRes)) },
                            )
                        }
                    }
                }
                NavHost(
                    navController = navController,
                    startDestination = startRoute(),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable(AppRoute.HOME) {
                        HomeRoute(
                            avatar = avatar,
                            onOpenDrawer = openDrawer,
                            onNotice = { mangaXVm.sendEvent(MangaXEvent.APP_NOTICE_DIALOG) },
                            onOpenSearch = { navController.navigate(AppRoute.SEARCH) },
                            // 详情 / 专题属于施工说明第 5 步，先落到占位页
                            onComicInfo = { _, _ -> navController.navigate(AppRoute.DETAIL) },
                            onTopic = { navController.navigate(AppRoute.DETAIL) },
                        )
                    }
                    composable(AppRoute.DISCOVER) {
                        DiscoverComicRoute(
                            // 漫画详情属于施工说明第 5 步，先落到占位页
                            onComicInfo = { _, _ -> navController.navigate(AppRoute.DETAIL) },
                        )
                    }
                    composable(AppRoute.DISCOVER_NOVEL) {
                        DiscoverNovelRoute(
                            onNovelInfo = { _, _ -> navController.navigate(AppRoute.DETAIL) },
                        )
                    }
                    composable(AppRoute.BOOKSHELF) {
                        BookshelfRoute(
                            onComicInfo = { _, _ -> navController.navigate(AppRoute.DETAIL) },
                            onNovelInfo = { _, _ -> navController.navigate(AppRoute.DETAIL) },
                        )
                    }
                    composable(AppRoute.ANIME) {
                        AnimeRoute(
                            onAnimeInfo = { _, _ -> navController.navigate(AppRoute.DETAIL) },
                        )
                    }
                    placeholder(AppRoute.MINE, mineR.string.mine_info)
                    placeholder(AppRoute.HISTORY, mainR.string.main_history)
                    placeholder(AppRoute.SETTINGS, homeR.string.home_settings)
                    placeholder(AppRoute.DOWNLOAD, mineR.string.mine_download)
                    placeholder(AppRoute.LOGIN, mineR.string.mine_login)
                    placeholder(AppRoute.REGISTER, mineR.string.mine_reg)
                    placeholder(AppRoute.SEARCH, homeR.string.home_search)
                    placeholder(AppRoute.DETAIL, R.string.app_compose_migration_detail)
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

/** 尚未迁移的页面：只显示标题与说明，避免把"点击没反应"当成 bug */
private fun NavGraphBuilder.placeholder(route: String, @StringRes titleRes: Int) {
    composable(route) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_compose_migration_desc),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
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
        loadIcon(icon, context.resources.getDimension(baseR.dimen.base_dp76)) { drawable -> avatar = drawable }
    }
    return avatar
}

/** 用户设置的初始页面对应的一级路由 */
private fun startRoute(): String = when (MangaXPreferencesConfig.mStartPage) {
    1 -> AppRoute.DISCOVER
    2 -> AppRoute.BOOKSHELF
    3 -> AppRoute.ANIME
    else -> AppRoute.HOME
}
