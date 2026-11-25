package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.toast
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.model.entity.BookType
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.compose.settings.SettingsDetailActions
import com.crow.module_main.ui.compose.settings.SettingsDetailContent
import com.crow.module_main.ui.compose.settings.SettingsRootScreen
import com.crow.module_main.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 设置根页面（Compose 版）。
 *
 * 只负责路由、两个需要 ViewModel 的动作（检查更新 / 加入群组），
 * 以及宽屏双栏时右栏的宿主能力（[SettingsDetailActions]）。
 *
 * 宽屏下二级页不再导航，而是由 [SettingsRootScreen] 的右栏直接渲染：
 * 那里拿不到 Fragment，所以重建 Activity、toast、清库这些动作必须从这里注入。
 * 窄屏仍然按原样跳转各二级 Fragment。
 */
class SettingsComposeFragment : Fragment(), SettingsDetailActions {

    private val mVm by viewModel<MainViewModel>()

    /** 宽屏右栏里"清除本地缓存"正在执行：两个入口都置灰，避免连点把同一个库删两次 */
    private var mIsClearing by mutableStateOf(false)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    SettingsRootScreen(
                        // 回调里只调本类方法，不在组合作用域里直接用 Fragment 扩展
                        onBack = { goBack() },
                        onOpenInterface = { navigateTo(mangaR.id.appInterfaceSettingsFragment) },
                                    onOpenTheme = { navigateTo(mangaR.id.appThemeSettingsFragment) },
                        onOpenSite = { navigateTo(mangaR.id.appSiteSettingsFragment) },
                        onOpenProxy = { navigateTo(mangaR.id.appProxySettingsFragment) },
                        onOpenStorage = { navigateTo(mangaR.id.appStorageSettingsFragment) },
                        onOpenAbout = { navigateTo(mangaR.id.appAboutFragment) },
                        onOpenComicSettings = { navigateTo(mangaR.id.appComicSettingsFragment) },
                        onOpenNovelSettings = { navigateTo(mangaR.id.appNovelSettingsFragment) },
                        // 软件更新页在这里只是切到右栏（宽屏），窄屏下没有对应 XML 目的地，
                        // 所以直接发起检查更新，行为与点「检查更新」一致
                        onOpenUpdate = { checkUpdate() },
                        detailContent = { tab ->
                            SettingsDetailContent(
                                tab = tab,
                                actions = this@SettingsComposeFragment,
                                embedded = true,
                                isClearing = mIsClearing,
                                onCheckUpdate = { checkUpdate() },
                                onOpenUpdateHistory = { navigateTo(mangaR.id.appUpdateHistoryFragment) },
                            )
                        },
                    )
                }
            }
        }
        return composeView
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        immersionPadding(view)
    }

    // ── SettingsDetailActions：宽屏右栏需要、但只有 Fragment 能做的事 ──

    override fun restartApp() {
        // 动态色彩 / 主题色只影响 Compose 配色，XML 页面要重建一次才能跟上
        requireActivity().recreate()
    }

    override fun notify(message: String) {
        toast(message)
    }

    override fun clearComicCache() {
        if (mIsClearing) return
        // 先置位再起协程：等协程调度到主线程再置位的话，连点两次会各起一个协程
        mIsClearing = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    appMangaXDatabase.mComicDao.clearAllComic()
                    appMangaXDatabase.mChapterDao.clearByType(BookType.COMIC)
                }
                toast("已清除本地漫画缓存")
            } finally {
                // 视图销毁会取消协程；标志位留在 true 的话，下次进来入口会一直是"清除中…"
                mIsClearing = false
            }
        }
    }

    override fun clearNovelCache() {
        if (mIsClearing) return
        mIsClearing = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    appMangaXDatabase.mChapterDao.clearByType(BookType.NOVEL)
                }
                toast("已清除本地轻小说缓存")
            } finally {
                mIsClearing = false
            }
        }
    }

    // ── 路由与动作 ──

    private fun navigateTo(resId: Int) {
        navigate(resId)
    }

    private fun goBack() {
        navigateBack()
    }

    private fun checkUpdate() {
        // 更新检查仍走旧链路：需要 ViewModel 发意图并弹更新对话框
        viewLifecycleOwner.lifecycleScope.launch {
            mVm.input(AppIntent.GetUpdate())
        }
        toast("正在检查更新…")
    }

    private fun joinGroup() {
        viewLifecycleOwner.lifecycleScope.launch {
            mVm.input(AppIntent.GetGroup())
        }
        toast("正在获取群链接…")
    }
}
