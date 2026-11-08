package com.crow.module_discover.ui.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.module_discover.R
import com.crow.module_discover.databinding.DiscoverFragmentNovelBinding
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.adapter.DiscoverNovelAdapterAdapter
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_discover/src/main/kotlin/com/crow/module_discover/ui/fragment
 * @Time: 2023/3/28 23:56
 * @Author: CrowForKotlin
 * @Description: DiscoverComicFragment
 * @formatter:on
 **************************/
class DiscoverNovelFragment : BaseMviFragment<DiscoverFragmentNovelBinding>() {

    companion object {

        /** Fully-qualified name of the novel detail screen. */
        private const val NOVEL_ACTIVITY = "com.crow.module_book.ui.activity.NovelActivity"

        fun newInstance() = DiscoverNovelFragment()
    }

    // 共享 发现VM
    private val mDiscoverVM by viewModel<DiscoverViewModel>()

    // 轻小说适配器
    private lateinit var mDiscoverNovelAdapter: DiscoverNovelAdapterAdapter

    private fun navigateBookNovelInfo(pathword: String, name: String) {
        // The detail is opened as its own screen. Navigating to it through the graph
        // returned without changing anything: the caller lives in the nested fragment
        // graph while the destination belongs to the activity graph.
        // Launched by class name: this module does not depend on module_book, and the
        // detail screen belongs to it.
        startActivity(
            Intent().apply {
                setClassName(requireContext(), NOVEL_ACTIVITY)
                putExtra(MangaXStrings.PATH_WORD, pathword)
                // `BookInfoFragment.mName` calls navigateBack() when the title argument
                // is missing, and that needs a NavController — which a standalone
                // screen does not have. Passing the title keeps that path unused.
                putExtra(MangaXStrings.NAME, name)
            }
        )
    }

    override fun getViewBinding(inflater: LayoutInflater) = DiscoverFragmentNovelBinding.inflate(inflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (mDiscoverVM.mNovelHomeData != null) return

        mDiscoverVM.input(DiscoverIntent.GetNovelHome())    // 获取发现主页
    }

    override fun initListener() {

        // 刷新 发送获取轻小说主页意图
        mBinding.discoverNovelRefresh.setOnRefreshListener {
            if (::mDiscoverNovelAdapter.isInitialized) mDiscoverNovelAdapter.refresh()
        }

    }

    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.discoverNovelAppbar.root, paddingNaviateBar = false)

        // 设置Title
        mBinding.discoverNovelAppbar.discoverAppbarToolbar.title = getString(R.string.discover_novel)

        // 初始化适配器
        mDiscoverNovelAdapter = DiscoverNovelAdapterAdapter { navigateBookNovelInfo(it.mPathWord.orEmpty(), it.mName.orEmpty()) }

        // 设置Rv适配器 添加页脚 回调则重试
        mBinding.discoverNovelRv.adapter = mDiscoverNovelAdapter.withLoadStateFooter(
            MangaXLoadStateAdapter { mDiscoverNovelAdapter.retry() })

        // 设置加载动画独占1行，轻小说卡片3行
        (mBinding.discoverNovelRv.layoutManager as GridLayoutManager).spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() { override fun getSpanSize(position: Int) = if (position == mDiscoverNovelAdapter.itemCount  && mDiscoverNovelAdapter.itemCount > 0) 3 else 1 }
    }

    override fun initObserver(savedInstanceState: Bundle?) {

        // 意图观察者
        mDiscoverVM.onOutput { intent ->
            when(intent) {
                is DiscoverIntent.GetNovelHome -> {
                    intent.mViewState
                        .doOnError { code, msg ->

                            // 解析地址失败 且 Resumed的状态才提示
                            if (code == BaseViewState.Error.UNKNOW_HOST && isResumed) mBinding.root.showSnackBar(msg ?: getString(mangaR.string.mangax_loading_error))
                            if (mDiscoverNovelAdapter.itemCount == 0) {
                                if (mDiscoverVM.mCurrentItem == 1) {
                                    mBinding.discoverNovelTipsError.animateFadeIn()
                                    // mBinding.discoverNovelAppbar.discoverAppbarTagText.animateFadeOutWithEndInVisibility()
                                    mBinding.discoverNovelRv.animateFadeOutInVisibility()
                                    // mBinding.discoverNovelAppbar.discoverAppbarTextPos.animateFadeOut().withEndAction { mBinding.discoverNovelRv.isInvisible = true }
                                } else {
                                    mBinding.discoverNovelTipsError.isVisible = true
                                    mBinding.discoverNovelRv.isInvisible = true
                                    // mBinding.discoverNovelAppbar.discoverAppbarTagText.isInvisible = true
                                    // mBinding.discoverNovelAppbar.discoverAppbarTextPos.isInvisible = true
                                }
                            }
                        }
                        .doOnSuccess() {
                            // 无条件隐藏：布局默认 gone 之后，成功路径不该再依赖"当前是否可见"判断。
                            // 视图重建会让绑定回到默认值，按旧写法会漏掉这一次隐藏。
                            mBinding.discoverNovelTipsError.isVisible = false
                            if (mBinding.discoverNovelRefresh.isRefreshing) mBinding.discoverNovelRefresh.finishRefresh()
                            // 错误提示 可见
                            if (mBinding.discoverNovelTipsError.isVisible) {
                                // mBinding.discoverNovelAppbar.discoverAppbarTagText.text = "全部 — 全部"
                                // mBinding.discoverNovelAppbar.discoverAppbarPosTotal.text = intent.novelHomeResp!!.mTotal.toString()

                                // 若VP 显示的是当前页 则动画淡入 否则直接显示
                                if (mDiscoverVM.mCurrentItem == 1) {
                                    mBinding.discoverNovelTipsError.animateFadeOutGone()
                                    // mBinding.discoverNovelAppbar.discoverAppbarTagText.animateFadeIn()
                                    // mBinding.discoverNovelAppbar.discoverAppbarTextPos.animateFadeIn()
                                    mBinding.discoverNovelRv.animateFadeIn()
                                } else {
                                    mBinding.discoverNovelTipsError.isVisible = false
                                    // mBinding.discoverNovelAppbar.discoverAppbarTagText.isVisible = true
                                    // mBinding.discoverNovelAppbar.discoverAppbarTextPos.isVisible = true
                                    mBinding.discoverNovelRv.isVisible = true
                                }
                            }
                        }
                }
                else -> {}
            }
        }

        // 收集状态 通知适配器
        repeatOnLifecycle {
            mDiscoverVM.mDiscoverNovelHomeFlowPager?.collect {
                // A pager created on an earlier visit still emits before this view has
                // built its adapter, so the collect waits for the view instead of
                // touching a lateinit that is not ready yet.
                if (::mDiscoverNovelAdapter.isInitialized) mDiscoverNovelAdapter.submitData(it)
            }
        }
    }
}
