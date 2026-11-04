package com.crow.module_book.ui.fragment.comic

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.module_book.databinding.BookFragmentComicDownloadBinding
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.ui.viewmodel.BookViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/ui/fragment
 * @Time: 2023/4/7 13:13
 * @Author: CrowForKotlin
 * @Description: AboutAuthor
 * @formatter:on
 **************************/
@SuppressLint("RestrictedApi")
class ComicDownloadFragment : BaseMviFragment<BookFragmentComicDownloadBinding>() {

    // mVm
    private val mVm by viewModel<BookViewModel>()

    private var mDownload: Download? = null

    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentComicDownloadBinding.inflate(inflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { mDownload = toTypeEntity<Download>(arguments?.getString(MangaXStrings.VALUE)) }
            .onFailure { navigateBack() }
            .getOrNull()
    }

    override fun initListener() {
        mBinding.toolbar.navigateIconClickGap { navigateBack() }
    }


    override fun initView(savedInstanceState: Bundle?) {
        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(
                top = insets.top,
                bottom = insets.bottom
            )
        }

        mDownload?.apply {

            initGroups(mGroups)

            initChapters(mChapterTabCount)
        }
    }

    private fun initGroups(groups: Map<String, Group>) {
        mBinding.groups.apply {
            if (tabCount != 0) { removeAllTabs() }
            groups.entries.forEach { entry ->
                addTab(
                    newTab()
                        .apply {
                            tag = entry.value.mPathWord
                            lifecycleScope.tryConvert(entry.value.mName, ::setText)
                        }
                )
            }
            if (tabCount > 0) {
                animateFadeIn()
            }
        }
    }

    private fun initChapters(tabItemCount: Int) {
        mBinding.chapters.apply {
            // 循环选项卡个数
            repeat(tabItemCount) {

                // 创建tab
                val tab = newTab()

                // 获取并设置text
                tab.text = if (it == 0) "1-100" else "${it * 100 + 1}-${it * 100 + 100}"

                // 添加Tab
                addTab(tab)
            }
            if (tabCount > 0) {
                animateFadeIn()
            }
        }
    }
}