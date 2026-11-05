@file:Suppress("ClickableViewAccessibility")
package com.crow.cutmangax.ui.fragment

//import com.crow.module_lolicon.R as loliconR
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.drawable.toDrawable
import androidx.drawerlayout.widget.DrawerLayout.DrawerListener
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
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXStrings
import com.crow.module_book.R as bookR
import androidx.core.os.bundleOf
import com.crow.mangax.model.MangaXPreferencesConfig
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
import com.crow.module_home.R as homeR
import com.crow.module_main.R as mainR
import com.crow.module_mine.R as mineR


/**
 * ● MainFragment
 *
 * ● 2024/7/24 10:15
 * @author crowforkotlin
 * @formatter:on
 */
class MainFragment : BaseMviFragment<AppFragmentMainBinding>() {

    private val mMangaXVm by globalViewModel<MangaXViewModel>()
    private var mAdapter: MineRvAdapter? = null
    private val mGestureDetector by lazy {
        GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                fragmentScope {
                    when(val id = mBinding.appMainFragmentFcv.getFragment<NavHostFragment>().navController.currentDestination?.id) {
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
        /*navController.graph = with(navHostFragment) {
            val graph = navController.navInflater.inflate(R.navigation.app_nav_main_fragment)
            if (MangaXPreferencesConfig.mAppMode == MODE_COPY) {
                graph.setStartDestination(R.id.main_menu_homepage)
            } else {
                graph.setStartDestination(mangaR.id.main_menu_discovery_comic)
            }
            graph
        }*/

        // drawer layout state
        if (arguments?.getBoolean("drawerState", false) == true) {
            mBinding.root.open()
        }

        // imme ui
        immersionPadding(mBinding.root) { _, insets, _ ->
            val top = insets.top
            mBinding.appMainFragmentFcv.updatePadding(top = top)
            mBinding.drawerConstraint.updatePadding(top = top)
            mBinding.bottomNavigation.updatePadding(bottom = insets.bottom)
        }

        // bottom navigation & navigation fragment
        setupWithNavController(mBinding.bottomNavigation, navController)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
    }

    override fun initListener() {
        mBinding.bottomNavigation.setItemOnTouchListener(mangaR.id.main_menu_discovery_comic) { _, event ->
            mGestureDetector.onTouchEvent(event)
        }
        mBinding.bottomNavigation.setItemOnTouchListener(mangaR.id.main_menu_bookshelf) { _, event ->
            mGestureDetector.onTouchEvent(event)
        }
        mBinding.bottomNavigation.setItemOnTouchListener(mangaR.id.main_menu_anime) { _, event ->
            mGestureDetector.onTouchEvent(event)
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
                    when(event.first) {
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
            if(list.first().mContent == getString(mineR.string.mine_info)) { return }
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
        mBinding.bottomNavigation.selectedItemId = mangaR.id.main_menu_discovery_comic
        viewLifecycleScope {
            delay(350)
            val host = mBinding.appMainFragmentFcv.getFragment<NavHostFragment>()
            runCatching {
                host.childFragmentManager.fragments
                    .filterIsInstance<com.crow.module_discover.ui.fragment.DiscoverComicFragment>()
                    .forEach { it.showNovelSide() }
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
                    MineItem(mangaR.drawable.base_ic_download_24dp, getString(mineR.string.mine_download)) {
                        findNavController().navigate(
                            mangaR.id.appDownloadManagerFragment, null, buildDefaultNavOption()
                        )
                    },
                    MineItem(mangaR.drawable.mangax_ic_user_24dp, getString(bookR.string.book_novel_section)) {
                        findNavController().navigate(
                            mangaR.id.main_menu_discovery_comic,
                            bundleOf(MangaXStrings.NOVEL_SECTION to true),
                            buildDefaultNavOption()
                        )
                    },
                    MineItem(mineR.drawable.mine_ic_history_24dp, getString(mainR.string.main_history)) {
                        findNavController().navigate(R.id.appHistoryFragment, null, buildDefaultNavOption())
                    },
                    MineItem(mangaR.drawable.mangax_ic_setting_24dp, getString(homeR.string.home_settings)) {
                        findNavController().navigate(R.id.appSettingsFragment, null, buildDefaultNavOption())
                    },
                    /*MineItem(mangaR.drawable.mangax_ic_setting_24dp, if (MangaXPreferencesConfig.mAppMode == MODE_COPY) getString(homeR.string.mode_hot) else getString(homeR.string.mode_copy)) {
                        if (MangaXPreferencesConfig.mAppMode == MODE_COPY) {
                            MangaXPreferencesConfig.saveAppMode(MODE_HOT)
                        } else {
                            MangaXPreferencesConfig.saveAppMode(MODE_COPY)
                        }
                        requireActivity().finish()
                        startActivity(Intent(mContext, MainActivity::class.java))
                    }*/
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
                    /*MineItem(mangaR.drawable.mangax_ic_setting_24dp, if (MangaXPreferencesConfig.mAppMode == MODE_COPY) getString(homeR.string.mode_hot) else getString(homeR.string.mode_copy)) {
                        if (MangaXPreferencesConfig.mAppMode == MODE_COPY) {
                            MangaXPreferencesConfig.saveAppMode(MODE_HOT)
                        } else {
                            MangaXPreferencesConfig.saveAppMode(MODE_COPY)
                        }
                        requireActivity().finish()
                        startActivity(Intent(mContext, MainActivity::class.java))
                    }*/
                )
            }
            submitList(items)
        }
    }
}
