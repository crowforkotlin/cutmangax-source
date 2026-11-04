package com.crow.module_home.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.os.bundleOf
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigate
import com.crow.module_home.R
import com.crow.module_home.databinding.HomeFragmentSearchNovelBinding
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.ui.adapter.SearchAdapterNovelRvAdapter
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

class SearchNovelFragment : BaseMviFragment<HomeFragmentSearchNovelBinding>() {

    private val mVm by lazy { requireParentFragment().viewModel<HomeViewModel>().value }

    private val mBaseEvent = BaseEvent.getSIngleInstance()

    private var mAdapter: SearchAdapterNovelRvAdapter? = null

    override fun getViewBinding(inflater: LayoutInflater) = HomeFragmentSearchNovelBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        mAdapter = SearchAdapterNovelRvAdapter(viewLifecycleOwner.lifecycleScope) {
            requireParentFragment().requireActivity().navigate(
                resId = mangaR.id.appNovelInfoFragment,
                args = bundleOf(MangaXStrings.NAME to it.mName, MangaXStrings.PATH_WORD to it.mPathWord),
                navOptions = buildDefaultNavOption()
            )
        }
        mBinding.homeSearchNovelRv.adapter = mAdapter
    }

    override fun initListener() {

        parentFragmentManager.setFragmentResultListener("HOME_SEARCH_RESULT_1", viewLifecycleOwner) { _, bundle ->
            if (bundle.getBoolean(MangaXStrings.VALUE)) {
                if (mVm.mSearching) return@setFragmentResultListener
                else { mVm.mSearching = true }
                mVm.input(
                    HomeIntent.SearchNovel(
                        bundle.getString("args") ?: return@setFragmentResultListener,
                        when (mBinding.homeSearchNovelChipGroup.checkedChipId) {
                            mBinding.homeSearchNovelChipAll.id -> ""
                            mBinding.homeSearchNovelChipName.id -> "name"
                            mBinding.homeSearchNovelChipAuthor.id -> "author"
                            else -> ""
                        }
                    )
                )
                mVm.mNovelSearchFlowPage?.onCollect(this) { mAdapter?.submitData(it) }
            } else {
                if (mBinding.homeSearchNovelRv.isVisible) mBinding.homeSearchNovelRv.animateFadeOutInVisibility()
                mBinding.homeSearchNovelTips.text = getString(R.string.home_search_tips)
                mBinding.homeSearchNovelTips.animateFadeIn()
            }
        }

        // 选中标签事件
        mBinding.homeSearchNovelChipGroup.setOnCheckedStateChangeListener { _, _ ->

            // 1秒间隔处理
            mBaseEvent.interval {

                // 淡入
                when (mBinding.homeSearchNovelChipGroup.checkedChipId) {
                    mBinding.homeSearchNovelChipAll.id -> mBinding.homeSearchNovelChipAll.animateFadeIn(
                        BASE_ANIM_300L
                    )

                    mBinding.homeSearchNovelChipName.id -> mBinding.homeSearchNovelChipName.animateFadeIn(
                        BASE_ANIM_300L
                    )

                    mBinding.homeSearchNovelChipAuthor.id -> mBinding.homeSearchNovelChipAuthor.animateFadeIn(
                        BASE_ANIM_300L
                    )
                }
                parentFragmentManager.setFragmentResult("HOME_SEARCH_VALUE", bundleOf("args" to 1))
            }
        }
    }
    override fun initObserver(savedInstanceState: Bundle?) {

        if (mVm.mNovelSearchFlowPage != null) {
            mVm.mNovelSearchFlowPage?.onCollect(this) {
                if (mBinding.homeSearchNovelTips.isVisible) {
                    mBinding.homeSearchNovelTips.animateFadeOutGone()
                }
                mAdapter?.submitData(it)
            }
        }

        mVm.onOutput { intent ->
            if (intent is HomeIntent.SearchNovel) {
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
                        if (intent.searchNovelResp!!.mTotal == 0) {
                            if (mBinding.homeSearchNovelTips.isGone) {
                                mBinding.homeSearchNovelRv.animateFadeOutInVisibility()
                                mBinding.homeSearchNovelTips.animateFadeIn()
                            }
                            return@doOnSuccess
                        } else {
                            if (mBinding.homeSearchNovelTips.isVisible) {
                                mBinding.homeSearchNovelRv.animateFadeIn()
                                mBinding.homeSearchNovelTips.animateFadeOut().withEndAction {
                                    mBinding.homeSearchNovelTips.isGone = true
                                    mBinding.homeSearchNovelTips.text = getString(R.string.home_saerch_null_result)
                                }
                            }
                        }
                    }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
    }
}