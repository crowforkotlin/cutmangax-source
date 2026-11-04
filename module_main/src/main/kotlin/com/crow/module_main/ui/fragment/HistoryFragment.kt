package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.onCollect
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.BaseErrorViewStub
import com.crow.base.ui.view.baseErrorViewStub
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.module_main.databinding.MainFragmentHistoryBinding
import com.crow.module_main.model.intent.MainIntent
import com.crow.module_main.ui.adapter.ComicHistoryListAdapter
import com.crow.module_main.ui.adapter.NovelHistoryListAdapter
import com.crow.module_main.ui.viewmodel.HistoryViewModel
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Job
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_main.ui.fragment
 * @Time: 2023/10/2 19:36
 * @Author: CrowForKotlin
 * @Description: HistoryFragment
 * @formatter:on
 **************************/
class HistoryFragment : BaseMviFragment<MainFragmentHistoryBinding>() {

    /**
     * History VM
     *
     * 2023-10-03 18:37:31 周二 下午
     */
    private val mVm by viewModel<HistoryViewModel>()

    /**
     * 漫画适配器
     *
     * 2023-10-04 16:59:58 周三 下午
     */
    private var mComicAdapter: ComicHistoryListAdapter? = null

    /**
     * 小说适配器
     *
     * 2023-10-04 17:00:17 周三 下午
     */
    private var mNovelAdapter: NovelHistoryListAdapter? = null 

    /**
     * 错误视图
     *
     * 2023-11-02 00:01:07 周四 上午
     * @author crowforkotlin
     */
    private var mError: BaseErrorViewStub? = null

    /**
     * 获取VB
     *
     * 2023-10-04 17:00:39 周三 下午
     */
    override fun getViewBinding(inflater: LayoutInflater) =
        MainFragmentHistoryBinding.inflate(layoutInflater)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mNovelAdapter = NovelHistoryListAdapter(viewLifecycleOwner.lifecycleScope) { name, pathword ->
            navigate(
                resId = mangaR.id.appNovelInfoFragment,
                args = bundleOf( MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
                navOptions = buildDefaultNavOption()
            )
        }
        mComicAdapter = ComicHistoryListAdapter(viewLifecycleOwner.lifecycleScope) { name, pathword ->
            navigate(
                resId = mangaR.id.appComicInfoFragment,
                args = bundleOf( MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
                navOptions = buildDefaultNavOption()
            )
        }
        mVm.input(MainIntent.GetComicHistory()) {
            mVm.mComicHistoryFlowPager?.onCollect(this@HistoryFragment) {
                mComicAdapter?.submitData(it)
            }
        }
        mVm.input(MainIntent.GetNovelHistory()) {
            mVm.mNovelHistoryFlowPager?.onCollect(this@HistoryFragment) {
                mNovelAdapter?.submitData(it)
            }
        }
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * 初始化视图
     *
     * 2023-10-04 17:00:47 周三 下午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionRoot()

        // 初始化错误视图
        mError = baseErrorViewStub(mBinding.error, viewLifecycleOwner.lifecycle) { mBinding.refresh.autoRefresh() }

        // 设置刷新时不允许列表滚动
        mBinding.refresh.setDisableContentWhenRefresh(true)

        // 刷新
        mBinding.refresh.autoRefreshAnimationOnly()

        // 初始化Rv
        when (mBinding.tablayout.selectedTabPosition) {
            0 -> initComicList()
            1 -> initNovelList()
        }
    }

    /**
     * 初始化监听器
     *
     * 2023-10-04 17:00:54 周三 下午
     */
    override fun initListener() {

        // 返回
        mBinding.topbar.navigateIconClickGap { navigateBack() }

        // 刷新监听
        mBinding.refresh.setOnRefreshListener {
            mComicAdapter?.retry()
            mNovelAdapter?.retry()
            mBinding.refresh.finishRefresh()
        }

        // Tablayout 事件
        mBinding.tablayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (mBinding.tablayout.selectedTabPosition) {
                    0 -> {
                        if (mBinding.comicList.adapter == null) initComicList()
                        mBinding.novelList.animateFadeOutInVisibility()
                        mBinding.comicList.animateFadeIn()
                    }

                    1 -> {
                        if (mBinding.novelList.adapter == null) initNovelList()
                        mBinding.comicList.animateFadeOutInVisibility()
                        mBinding.novelList.animateFadeIn()
                    }
                }
            }
        })

        // 返回
        mBinding.topbar.navigateIconClickGap { navigateBack() }
    }

    /**
     * 初始化观察者
     *
     * 2023-10-04 17:01:33 周三 下午
     */
    override fun initObserver(saveInstanceState: Bundle?) {

        mVm.onOutput { intent ->
            when (intent) {
                is MainIntent.GetComicHistory -> {
                    intent.mViewState
                        .doOnError { code, msg ->
                            mBinding.refresh.finishRefresh()
                            intent.withState {
                                mBinding.root.processTokenError(code, msg) {
                                    navigate(
                                        resId = mangaR.id.appMineLoginFragment,
                                        args = null,
                                        navOptions = buildDefaultNavOption()
                                    )
                                }
                                if (mComicAdapter?.itemCount == 0) {
                                    mBinding.comicList.animateFadeOutInVisibility()
                                    if (mError?.isGone() == true) mError?.loadLayout(
                                        visible = true,
                                        animation = true
                                    )
                                }
                                if (mNovelAdapter?.itemCount == 0) {
                                    mBinding.novelList.animateFadeOutInVisibility()
                                    if (mError?.isGone() == true) mError?.loadLayout(
                                        visible = true,
                                        animation = true
                                    )
                                }
                            }
                        }
                        .doOnSuccess {
                            mBinding.refresh.finishRefresh()
                            if (mError?.isVisible() == true) {
                                mError?.loadLayout(visible = false, animation = true)
                            }
                            when (mBinding.tablayout.selectedTabPosition) {
                                0 -> {
                                    if (mBinding.comicList.isInvisible) {
                                        mBinding.comicList.animateFadeIn()
                                    }
                                }

                                else -> {
                                    if (mBinding.novelList.isInvisible) {
                                        mBinding.novelList.animateFadeIn()
                                    }
                                }
                            }
                        }
                }
            }
        }
    }

    /**
     * Lifecycle onDestroyView
     *
     * 2023-11-01 23:51:04 周三 下午
     * @author crowforkotlin
     */
    override fun onDestroyView() {
        super.onDestroyView()
        mError = null
        mNovelAdapter = null
        mComicAdapter = null
    }

    /**
     * 初始化漫画列表
     *
     * 2023-10-04 17:01:58 周三 下午
     */
    private fun initComicList() {

        // 可见
        if (mBinding.comicList.isInvisible) mBinding.comicList.isVisible = true

        // 初始化适配器
        mBinding.comicList.adapter = mNovelAdapter

        // 添加Footer
        mBinding.comicList.adapter =
            mComicAdapter?.withLoadStateFooter(MangaXLoadStateAdapter { mComicAdapter?.retry() })
    }

    /**
     * 初始化轻小说列表
     *
     * 2023-10-04 17:02:07 周三 下午
     */
    private fun initNovelList() {

        // 可见
        if (mBinding.novelList.isInvisible) mBinding.novelList.isVisible = true

        // 初始化适配器
        mBinding.novelList.adapter = mNovelAdapter

        // 添加Footer
        mBinding.novelList.adapter =
            mNovelAdapter?.withLoadStateFooter(MangaXLoadStateAdapter { mNovelAdapter?.retry() })
    }
}