@file:Suppress("ClickableViewAccessibility")
package com.crow.cutmangax.ui.fragment

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.drawerlayout.widget.DrawerLayout.DrawerListener
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.ui.NavigationUI.setupWithNavController
import coil3.asDrawable
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowConversionToBitmap
import coil3.request.transformations
import coil3.size.Scale
import coil3.transform.CircleCropTransformation
import com.crow.base.application.app
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.immersionSafePadding
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.tools.extensions.windowSizeClass
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.model.entity.MineItem
import com.crow.module_mine.ui.adapter.MineRvAdapter
import com.crow.cutmangax.R
import com.crow.cutmangax.databinding.AppFragmentMainBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_book.R as bookR
import com.crow.module_home.R as homeR
import com.crow.module_main.R as mainR
import com.crow.module_mine.R as mineR


/**
 * ● MainFragment
 *
 * 应用外壳：抽屉 + 一级导航 + NavHost，全部是 View 实现。
 *
 * 曾经把抽屉内容、底部/侧边导航换成 Compose，结果页面根 ComposeView 被父容器按
 * 「未指定宽度」测量（Compose 把 UNSPECIFIED 当成无限宽），Material3 顶栏拿到无限宽
 * 直接崩在 AppBar.kt 的 layout()。所以外壳回到 View：导航栏与抽屉用 Material 控件，
 * 只有页面内容是 Compose。
 *
 * 横屏适配保留：宽窗口（平板、折叠屏展开、手机横屏）用侧边 NavigationRail，
 * 窄窗口用底部 BottomNavigationView，两者共用同一份 menu，按窗口宽度切换显示。
 *
 * ● 2024/7/24 10:15
 * @author crowforkotlin
 * @formatter:on
 */
class MainFragment : BaseMviFragment<AppFragmentMainBinding>() {

    companion object {
        /**
         * 初始页面是否已应用。
         *
         * 放进程级而不是 savedInstanceState：从设置/下载页返回时 Fragment 视图会重建，
         * 而 savedInstanceState 未必是 null 的时机很微妙。用一次性标记可以保证
         * "只在冷启动跳一次"，返回时不会再把导航栈改回初始页。
         */
        private var sStartPageApplied = false
    }

    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    private var mAdapter: MineRvAdapter? = null
    private var mNavController: NavController? = null

    private val mGestureDetector by lazy {
        GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                fragmentScope {
                    when (val id = mBinding.appMainFragmentFcv.getFragment<NavHostFragment>().navController.currentDestination?.id) {
                        mangaR.id.main_menu_homepage -> {
                            mMangaXVm.sendEvent(MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP, id)
                        }
                        mangaR.id.main_menu_discovery_comic -> {
                            mMangaXVm.sendEvent(MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP, id)
                        }
                        mangaR.id.main_menu_bookshelf -> {
                            mMangaXVm.sendEvent(MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP, id)
                        }
                        mangaR.id.main_menu_anime -> { mMangaXVm.sendEvent(MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP, id) }
                    }
                }
                return super.onDoubleTap(e)
            }
        })
    }

    override fun getViewBinding(inflater: LayoutInflater) = AppFragmentMainBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        val navHostFragment = mBinding.appMainFragmentFcv.getFragment<NavHostFragment>()
        val navController = navHostFragment.navController
        mNavController = navController

        // drawer layout state
        if (arguments?.getBoolean("drawerState", false) == true) {
            mBinding.root.open()
        }

        // 先定导航形态，再补 insets：insets 回调里要按「当前显示的是侧边栏还是底栏」分边距
        applyAdaptiveNavigation()

        // imme ui
        immersionSafePadding(mBinding.root) { _, insets ->
            // 横屏时挖孔/侧边手势条在左右两侧，内容要避开它们，否则会被挡住；
            // 有侧边导航栏时左内边距由侧边栏自己吃，内容不需要再让
            val useRail = mBinding.navigationRail.isVisible
            mBinding.appMainFragmentFcv.updatePadding(
                top = insets.top,
                left = if (useRail) 0 else insets.left,
                right = insets.right,
            )
            // 抽屉是整屏铺满的，左右两侧同样要避开横屏时的挖孔
            mBinding.drawerConstraint.updatePadding(top = insets.top, left = insets.left, right = insets.right)
            if (useRail) {
                mBinding.navigationRail.updatePadding(top = insets.top, left = insets.left, bottom = insets.bottom)
            } else {
                mBinding.bottomNavigation.updatePadding(bottom = insets.bottom)
            }
        }

        // 初始页面：整个进程只应用一次。
        //
        // 之前用 savedInstanceState == null 判断，从设置/下载页返回时这个条件可能为真，
        // 于是又把底栏强行指回初始页：底栏停留在"漫画"，内容却跳回主页。
        // 改成进程级一次性标记后，返回时既不会再导航，也不会出现底栏与内容不一致。
        if (!sStartPageApplied) {
            sStartPageApplied = true
            selectTab(startPageDestination())
        } else {
            // 兜底：让导航栏选中项始终跟随导航栈当前页，避免历史遗留的不一致
            navController.currentDestination?.id?.let { dest ->
                if (activeNavigation().selectedItemId != dest) {
                    selectTab(dest)
                }
            }
        }
    }

    /**
     * 按窗口尺寸分档选择导航形态。
     *
     * 判断依据是 [WindowSizeClass]（断点同 Material 3），不是只看宽度：
     * - 手机横屏：宽中等 + 高紧凑，高度本来就紧张，再压一条底栏列表只剩几行 → 侧栏；
     * - 平板/折叠屏展开：宽中等以上 + 高度充足 → 侧栏；
     * - 手机竖屏：宽紧凑 → 底栏。
     * 只给当前可见的那个导航栏接 NavController，两套导航栏同时接线会各自响应点击。
     */
    private fun applyAdaptiveNavigation() {
        val navController = mNavController ?: return
        val useRail = requireContext().windowSizeClass().isWidthAtLeastMedium
        mBinding.navigationRail.isVisible = useRail
        mBinding.bottomNavigation.isVisible = !useRail
        if (useRail) {
            setupWithNavController(mBinding.navigationRail, navController)
        } else {
            setupWithNavController(mBinding.bottomNavigation, navController)
        }
        applyBottomNavTint()
    }

    /** 当前可见的导航栏。侧边栏与底栏共用同一份 menu，item id 相同 */
    private fun activeNavigation() = if (mBinding.navigationRail.isVisible) {
        mBinding.navigationRail
    } else {
        mBinding.bottomNavigation
    }

    /** 选中导航项：只操作当前可见的那个导航栏 */
    private fun selectTab(itemId: Int) {
        val navigation = activeNavigation()
        if (navigation.selectedItemId != itemId) navigation.selectedItemId = itemId
    }

    /**
     * 底栏图标与文字着色跟随主题色系。
     *
     * 不用 XML 的 ColorStateList：里面引用 ?attr/colorPrimary 时，
     * Material 的 NavigationBarMenuView 在构造期解析会拿到 Resource ID #0x0 并崩溃。
     * 改成运行期用主题属性拼一个 ColorStateList，等价且安全。
     */
    private fun applyBottomNavTint() {
        val checked = MangaXThemeExt.themeColor(
            requireContext(), com.google.android.material.R.attr.colorPrimary, 0
        )
        val normal = MangaXThemeExt.themeColor(
            requireContext(), com.google.android.material.R.attr.colorOnSurfaceVariant, 0
        )
        val tint = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(checked, normal),
        )
        mBinding.bottomNavigation.itemIconTintList = tint
        mBinding.bottomNavigation.itemTextColor = tint
        // 侧边栏与底栏共用同一份配色；两个视图在布局里都常驻，只是按窗口宽度显示其中一个
        mBinding.navigationRail.itemIconTintList = tint
        mBinding.navigationRail.itemTextColor = tint
    }

    /** 用户设置的初始页面对应的导航 item id */
    private fun startPageDestination(): Int = when (MangaXPreferencesConfig.mStartPage) {
        1 -> mangaR.id.main_menu_discovery_comic
        2 -> mangaR.id.main_menu_bookshelf
        3 -> mangaR.id.main_menu_anime
        else -> mangaR.id.main_menu_homepage
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
    }

    override fun initListener() {
        // 双击导航项：滚回顶部并刷新。底栏与侧边栏都要挂，两者共用同一份 menu。
        //
        // 监听器返回 false（不消费事件）：NavigationBarView 还要靠这次触摸完成自己的
        // 单击选中/涟漪。早先返回 onTouchEvent 的结果会把 DOWN 吞掉，单击响应和双击判定
        // 都不稳定。
        listOf(mBinding.bottomNavigation, mBinding.navigationRail).forEach { navigation ->
            navigation.setItemOnTouchListener(mangaR.id.main_menu_homepage) { _, event ->
                mGestureDetector.onTouchEvent(event)
                false
            }
            navigation.setItemOnTouchListener(mangaR.id.main_menu_discovery_comic) { _, event ->
                mGestureDetector.onTouchEvent(event)
                false
            }
            navigation.setItemOnTouchListener(mangaR.id.main_menu_bookshelf) { _, event ->
                mGestureDetector.onTouchEvent(event)
                false
            }
            navigation.setItemOnTouchListener(mangaR.id.main_menu_anime) { _, event ->
                mGestureDetector.onTouchEvent(event)
                false
            }
        }
        mBinding.root.addDrawerListener(object : DrawerListener {
            override fun onDrawerSlide(p0: View, p1: Float) { }
            override fun onDrawerStateChanged(p0: Int) { }
            override fun onDrawerOpened(p0: View) { arguments?.putBoolean("drawerState", true) }
            override fun onDrawerClosed(p0: View) { arguments?.putBoolean("drawerState", false) }
        })
    }

    override fun initObserver(saveInstanceState: Bundle?) {
        viewLifecycleScope {
            mMangaXVm.mEvent.collectLatest { event ->
                fragmentScope {
                    when (event.first) {
                        MangaXEvent.OPEN_DRAWER -> { mBinding.root.open() }
                    }
                }
            }
        }
        viewLifecycleScope {
            mMangaXVm.mAccount.collectLatest { account ->
                fragmentScope {
                    initAdapter()
                    if (account == null) {
                        loadIcon(null, resources.getDimension(baseR.dimen.base_dp24)) { mBinding.userIcon.setImageDrawable(it) }
                    } else {
                        launch {
                            val size = resources.getDimension(baseR.dimen.base_dp24)
                            app.imageLoader.execute(
                                ImageRequest.Builder(app)
                                    .data(com.crow.mangax.R.drawable.base_icon_app)
                                    .allowConversionToBitmap(true)
                                    .transformations(CircleCropTransformation())
                                    .scale(Scale.FIT)
                                    .decoderFactory { result, option, _->
                                        Decoder { DecodeResult( image = BitmapFactory.decodeStream(result.source.source().inputStream()).toDrawable(option.context.resources).asImage(), false) }
                                    }
                                    .target { mBinding.userIcon.setImageDrawable(it.asDrawable(resources)) }
                                    .build()
                            )
                            loadIcon(account.mIcon, size) { mBinding.userIcon.setImageDrawable(it) }
                        }
                        updateAdapter()
                    }
                }
            }
        }
    }

    private fun updateAdapter() {
        mAdapter?.apply {
            val list = currentList.toMutableList()
            if (list.first().mContent == getString(mineR.string.mine_info)) { return }
            submitList(list.apply {
                removeAt(0)
                removeAt(0)
                add(0, MineItem(mangaR.drawable.mangax_ic_user_24dp, getString(mineR.string.mine_info)) {
                    findNavController().navigate(R.id.appMineupdateinfofragment, null, buildDefaultNavOption())
                })
                add(1, MineItem(mangaR.drawable.base_ic_download_24dp, getString(mineR.string.mine_download)) {
                    findNavController().navigate(
                        mangaR.id.appDownloadManagerFragment, null, buildDefaultNavOption()
                    )
                })
            })
        }
    }


    /**
     * Opens the novel side of the discover screen.
     *
     * The bottom navigation owns the nested nav controller, so the destination can
     * only be reached after that tab is selected; navigating it from the drawer's
     * controller throws `Navigation action/destination ... cannot be found`.
     */
    private fun openNovelSection() {
        mBinding.root.close()
        // 记住进入前的底部页。轻小说列表挂在 Activity 图，切换底部页只是为了
        // 让嵌套图实例化出 DiscoverComicFragment 把它推上去；不还原的话，
        // 返回时露出的嵌套图会停在漫画页。
        val previousItemId = activeNavigation().selectedItemId
        selectTab(mangaR.id.main_menu_discovery_comic)
        viewLifecycleScope {
            delay(350)
            val host = mBinding.appMainFragmentFcv.getFragment<NavHostFragment>()
            runCatching {
                host.childFragmentManager.fragments
                    .filterIsInstance<com.crow.module_discover.ui.fragment.DiscoverComicFragment>()
                    .forEach { it.showNovelSide() }
            }
            // 还原进入前的底部页，返回时回到原页面而不是漫画页。
            if (previousItemId != View.NO_ID && previousItemId != mangaR.id.main_menu_discovery_comic) {
                selectTab(previousItemId)
            }
        }
    }

    private fun initAdapter() {
        if (mBinding.mineList.adapter != null) return
        mBinding.mineList.adapter = MineRvAdapter().apply {
            mAdapter = this
            val items = if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) {
                listOf(
                    MineItem(mangaR.drawable.mangax_ic_user_24dp, getString(mineR.string.mine_info)) {
                        findNavController().navigate(R.id.appMineupdateinfofragment, null, buildDefaultNavOption())
                    },
                    MineItem(mangaR.drawable.base_ic_download_24dp, getString(mineR.string.mine_download)) {
                        // Lists what the chapter download screen already stored.
                        findNavController().navigate(
                            mangaR.id.appDownloadManagerFragment, null, buildDefaultNavOption()
                        )
                    },
                    MineItem(mangaR.drawable.mangax_ic_user_24dp, getString(bookR.string.book_novel_section)) {
                        // Novels have no bottom tab of their own. Selecting the 漫画 tab
                        // moves to the right graph; the nested controller then opens the
                        // novel side, which lives in that graph and not here.
                        openNovelSection()
                    },
                    MineItem(mineR.drawable.mine_ic_history_24dp, getString(mainR.string.main_history)) {
                        findNavController().navigate(R.id.appHistoryFragment, null, buildDefaultNavOption())
                    },
                    MineItem(mangaR.drawable.mangax_ic_setting_24dp, getString(homeR.string.home_settings)) {
                        findNavController().navigate(R.id.appSettingsFragment, null, buildDefaultNavOption())
                    },
                )
            } else {
                listOf(
                    MineItem(mineR.drawable.mine_ic_login_24dp, getString(mineR.string.mine_login)) {
                        findNavController().navigate(mangaR.id.appMineLoginFragment, null, buildDefaultNavOption())
                    },
                    MineItem(mineR.drawable.mine_ic_reg_24dp, getString(mineR.string.mine_reg)) {
                        findNavController().navigate(R.id.appMineregFragment, null, buildDefaultNavOption())
                    },
                    MineItem(mangaR.drawable.base_ic_download_24dp, getString(mineR.string.mine_download)) {
                        // The download list does not need an account.
                        findNavController().navigate(
                            mangaR.id.appDownloadManagerFragment, null, buildDefaultNavOption()
                        )
                    },
                    MineItem(mangaR.drawable.mangax_ic_user_24dp, getString(bookR.string.book_novel_section)) {
                        // Novels have no bottom tab of their own. Selecting the 漫画 tab
                        // moves to the right graph; the nested controller then opens the
                        // novel side, which lives in that graph and not here.
                        openNovelSection()
                    },
                    MineItem(mineR.drawable.mine_ic_history_24dp, getString(mainR.string.main_history)) {
                        findNavController().navigate(R.id.appHistoryFragment, null, buildDefaultNavOption())
                    },
                    MineItem(mangaR.drawable.mangax_ic_setting_24dp, getString(homeR.string.home_settings)) {
                        findNavController().navigate(R.id.appSettingsFragment, null, buildDefaultNavOption())
                    },
                )
            }
            submitList(items)
        }
    }
}
