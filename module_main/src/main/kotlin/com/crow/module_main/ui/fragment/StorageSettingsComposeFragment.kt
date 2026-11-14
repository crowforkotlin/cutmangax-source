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
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.model.entity.BookType
import com.crow.module_main.ui.compose.settings.SettingsDetailActions
import com.crow.module_main.ui.compose.settings.SettingsDetailContent
import com.crow.module_main.ui.compose.settings.SettingsTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 缓存与存储（Compose 版）。
 *
 * 页面内容与宽屏双栏右栏里渲染的是同一份 [SettingsDetailContent]；
 * 这里补窄屏需要的宿主能力：返回导航、清库与结果提示。
 * 两个清除动作互相独立——漫画清页级表（reader_table）+ 漫画类型的章表记录，
 * 小说只清小说类型的章表记录：小说阅读器不写页级表，没有别的可清。
 */
class StorageSettingsComposeFragment : Fragment(), SettingsDetailActions {

    /** 清除中：置灰两个入口，避免连点把同一个库删两次、弹两次 toast */
    private var mIsClearing by mutableStateOf(false)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    SettingsDetailContent(
                        tab = SettingsTab.STORAGE,
                        actions = this@StorageSettingsComposeFragment,
                        onBack = { goBack() },
                        isClearing = mIsClearing,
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

    private fun goBack() {
        navigateBack()
    }

    /** 清除本地漫画缓存：页级表（reader_table）+ 章表里漫画类型的记录 */
    override fun clearComicCache() {
        if (mIsClearing) return
        // 先置位再起协程：等协程调度到主线程再置位的话，连点两次会各起一个协程，
        // 把同一个库删两遍、弹两次 toast
        mIsClearing = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    appMangaXDatabase.mComicDao.clearAllComic()
                    appMangaXDatabase.mChapterDao.clearByType(BookType.COMIC)
                }
                toast("已清除本地漫画缓存")
            } finally {
                // 视图销毁会取消协程；标志位留在 true 的话，下次进来两个入口会一直是"清除中…"
                mIsClearing = false
            }
        }
    }

    /** 清除本地小说缓存：小说只有章表记录（阅读器不写页级表） */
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
}
