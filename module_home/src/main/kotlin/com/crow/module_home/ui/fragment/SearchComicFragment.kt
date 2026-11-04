
package com.crow.module_home.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.os.bundleOf
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.module_home.R
import com.crow.module_home.databinding.HomeFragmentSearchComicBinding
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.ui.adapter.SearchAdapterComicRvAdapter
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

class SearchComicFragment : BaseMviFragment<HomeFragmentSearchComicBinding>() {

    private val mVm by lazy { requireParentFragment().viewModel<HomeViewModel>().value }
    private val mBaseEvent = BaseEvent.newInstance()
    private var mAdapter: SearchAdapterComicRvAdapter? = null

    override fun getViewBinding(inflater: LayoutInflater) = HomeFragmentSearchComicBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        mAdapter = SearchAdapterComicRvAdapter(viewLifecycleOwner.lifecycleScope) {
            requireParentFragment().requireActivity().navigate(
                resId = mangaR.id.appComicInfoFragment,
                args = bundleOf(MangaXStrings.NAME to it.mName, MangaXStrings.PATH_WORD to it.mPathWord),
                navOptions = buildDefaultNavOption()
            )
        }

        // 设置适配器
        mBinding.homeSearchComicRv.adapter = mAdapter?.withLoadStateFooter(MangaXLoadStateAdapter { mAdapter?.retry() })

        // 设置加载动画独占1行，漫画卡片3行
        (mBinding.homeSearchComicRv.layoutManager as GridLayoutManager).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val itemCount = mAdapter?.itemCount ?: 0
                    return if (position == itemCount && itemCount > 0) 3
                    else 1
                }
            }
        }
    }

    override fun initListener() {

        parentFragmentManager.setFragmentResultListener("HOME_SEARCH_RESULT_0", viewLifecycleOwner) { _, bundle ->
            if(bundle.getBoolean(MangaXStrings.VALUE)) {
                if (mVm.mSearching) return@setFragmentResultListener
                else { mVm.mSearching = true }
                mVm.input(HomeIntent.SearchComic(bundle.getString("args") ?: return@setFragmentResultListener, when(mBinding.homeSearchComicChipGroup.checkedChipId) {
                    mBinding.homeSearchComicChipAll.id -> ""
                    mBinding.homeSearchComicChipName.id -> "name"
                    mBinding.homeSearchComicChipAuthor.id -> "author"
                    mBinding.homeSearchComicChipLocal.id -> "local"
                    else -> ""
                }))
                mVm.mComicSearchFlowPage?.onCollect(this) {
                    mAdapter?.submitData(it)
                }
            } else {
                if (mBinding.homeSearchComicRv.isVisible) mBinding.homeSearchComicRv.animateFadeOutInVisibility()
                mBinding.homeSearchComicTips.text = getString(R.string.home_search_tips)
                mBinding.homeSearchComicTips.animateFadeIn()
            }
        }

        // 选中标签事件
        mBinding.homeSearchComicChipGroup.setOnCheckedStateChangeListener { _, _ ->

            // 1秒间隔处理
            mBaseEvent.interval {

                // 淡入
                when(mBinding.homeSearchComicChipGroup.checkedChipId) {
                    mBinding.homeSearchComicChipAll.id -> mBinding.homeSearchComicChipAll.animateFadeIn(BASE_ANIM_300L)
                    mBinding.homeSearchComicChipName.id -> mBinding.homeSearchComicChipName.animateFadeIn(BASE_ANIM_300L)
                    mBinding.homeSearchComicChipAuthor.id -> mBinding.homeSearchComicChipAuthor.animateFadeIn(BASE_ANIM_300L)
                    mBinding.homeSearchComicChipLocal.id -> mBinding.homeSearchComicChipLocal.animateFadeIn(BASE_ANIM_300L)
                }

                parentFragmentManager.setFragmentResult("HOME_SEARCH_VALUE", bundleOf("args" to 0))
            }
        }
    }

    override fun initObserver(saveInstanceState: Bundle?) {

        if (mVm.mComicSearchFlowPage != null) {
            mVm.mComicSearchFlowPage?.onCollect(this) {
                if (mBinding.homeSearchComicTips.isVisible) {
                    mBinding.homeSearchComicTips.animateFadeOutGone()
                }
                mAdapter?.submitData(it)
            }
        }

        mVm.onOutput { intent ->
            when(intent) {
                is HomeIntent.SearchComic -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            mVm.mSearching = false
                            parentFragmentManager.setFragmentResult("HOME_SEARCH_REFRESH_COMPLETE", bundleOf())
                            toast(getString(com.crow.mangax.R.string.mangax_unknow_error))
                        }
                        .doOnSuccess {
                            parentFragmentManager.setFragmentResult("HOME_SEARCH_REFRESH_COMPLETE", bundleOf())
                            if (!mVm.mSearching) return@doOnSuccess
                            mVm.mSearching = false
//                            intent.searchComicResp!!.mTotal.log()
                            if (intent.searchComicResp!!.mTotal == 0) {
                                if (mBinding.homeSearchComicTips.isGone) {
                                    mBinding.homeSearchComicRv.animateFadeOutInVisibility()
                                    mBinding.homeSearchComicTips.animateFadeIn()
                                }
                            } else {
                                if (mBinding.homeSearchComicTips.isVisible) {
                                    mBinding.homeSearchComicRv.animateFadeIn()
                                    mBinding.homeSearchComicTips.animateFadeOut().withEndAction {
                                        mBinding.homeSearchComicTips.isGone = true
                                        mBinding.homeSearchComicTips.text = getString(R.string.home_saerch_null_result)
                                    }
                                }
                            }
                        }
                }
                else -> {}
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
    }
}