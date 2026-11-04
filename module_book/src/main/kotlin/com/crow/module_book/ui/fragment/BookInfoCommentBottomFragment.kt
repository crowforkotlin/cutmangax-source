package com.crow.module_book.ui.fragment

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.graphics.ColorUtils
import androidx.core.os.bundleOf
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withCreated
import androidx.paging.PagingData
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.isAllWhiteSpace
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviBottomSheetDialogFragment
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentInfoCommentBinding
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.ui.adapter.comic.ComicTotalCommentRvAdapter
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

class BookInfoCommentBottomFragment : BaseMviBottomSheetDialogFragment<BookFragmentInfoCommentBinding>() {

    private val mVm by viewModel<BookViewModel>()

    private var mAdapter: ComicTotalCommentRvAdapter? = null

    private var mUuid: String? = null

    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentInfoCommentBinding.inflate(layoutInflater)


    override fun onCreate(savedInstanceState: Bundle?) {
        mUuid = arguments?.getString(MangaXStrings.ID, "")
        if (mUuid == null) {
            toast(getString(mangaR.string.mangax_loading_error))
            dismiss()
        }
        super.onCreate(savedInstanceState)
//        setStyle(STYLE_NORMAL, mangaR.style.MangaX_ModalBottomSheetDialog);
    }

    override fun onStart() {
        super.onStart()

        dialog?.let { dialog ->
            // 配置行为
            (dialog as BottomSheetDialog).apply {
                dismissWithAnimation = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.isDraggable = false
                behavior.saveFlags = BottomSheetBehavior.SAVE_ALL
            }

            // 沉浸式
            dialog.window?.let { window ->
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = ColorUtils.setAlphaComponent(Color.TRANSPARENT, 0)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightNavigationBars = !MangaXThemeExt.isDarkMode()
                }
            }

            // 设置BottomSheet的 高度
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
                layoutParams!!.height = ViewGroup.LayoutParams.MATCH_PARENT
                layoutParams!!.width = ViewGroup.LayoutParams.MATCH_PARENT
            }
        }
    }

    override fun initObserver(saveInstanceState: Bundle?) {

        toCollectCommentState()

        mVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetComicTotalComment -> {
                    intent.mViewState
                        .doOnError { _, _ -> if (mBinding.refresh.isRefreshing) { launchDelay(500L) { mBinding.refresh.isRefreshing = false } } }
                        .doOnSuccess {
                            if (mBinding.refresh.isRefreshing) { launchDelay(500L) { mBinding.refresh.isRefreshing = false } }
                            intent.resp?.let {
                                val total = it.mTotal ?: 0
                                if (arguments == null) { arguments = bundleOf("total" to total) }
                                else requireArguments().putInt("total", total)
                                mBinding.commentTopbar.title = getString(R.string.book_comment_comic_title_count, total)
                            }
                        }
                }
                is BookIntent.SubmitComicTotalComment -> {
                    intent.mViewState
                        .doOnLoading { mBinding.commentSubmit.isEnabled = false }
                        .doOnError { _, _ ->
                            launchDelay(BASE_ANIM_300L) { mBinding.refresh.isRefreshing = false }
                            mBinding.commentSubmit.isEnabled = true
                            toast(getString(mangaR.string.mangax_loading_error))
                        }
                        .doOnSuccess {
                            launchDelay(BASE_ANIM_300L) { mBinding.refresh.isRefreshing = false }
                            mBinding.commentSubmit.isEnabled = true
                            mBinding.commentInputEdit.text = null
                            if(intent.resp?.mCode == 200) toast(getString(R.string.book_comment_success))
                            else  {
                                viewLifecycleOwner.lifecycleScope.tryConvert(intent.resp?.mMessage ?: return@doOnSuccess run { toast(getString(mangaR.string.mangax_loading_error)) }) { toast(it) }
                            }
                        }
                }
            }
        }
    }

    override fun initListener() {
        mBinding.refresh.setOnRefreshListener {
            launchDelay(BASE_ANIM_300L shl 1) { mBinding.refresh.isRefreshing = false }
            toCollectCommentState(true)
        }

        mBinding.commentTopbar.navigateIconClickGap {
            (requireActivity().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).apply {
                if(isAcceptingText) {
                    hideSoftInputFromWindow(mBinding.root.windowToken, 0)
                }
            }
            dismiss()
        }

        mBinding.commentSubmit.setClickListener {
            val text = (mBinding.commentInputEdit.text ?: "").toString()
            when {
                MangaXPreferencesConfig.mCopyToken.isEmpty() -> {
                    toast(getString(com.crow.mangax.R.string.mangax_token_error_relogin))
                }
                text.isEmpty() || text.isAllWhiteSpace() -> {
                    toast(getString(R.string.book_comment_edit_not_empty))
                }
                text.length > 200 -> {
                    toast(getString(R.string.book_comment_edit_length_invalid))
                }
                else -> {
                    mVm.input(BookIntent.SubmitComicTotalComment(mUuid ?: return@setClickListener, text))
                }
            }
        }
    }

    override fun initView(bundle: Bundle?) {
        mBinding.refresh.isRefreshing = true

        arguments?.let {
            mBinding.commentTopbar.title = getString(R.string.book_comment_comic_title_count, it.getInt("total", 0))
            it.getString(MangaXStrings.NAME)?.let { title -> lifecycleScope.tryConvert(title, mBinding.commentTopbar::setSubtitle) }
        }

        // 初始化适配器
        mBinding.commentList.adapter = ComicTotalCommentRvAdapter(viewLifecycleOwner.lifecycleScope) { }.run {
            mAdapter = this
            withLoadStateFooter(MangaXLoadStateAdapter { retry() })
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
    }

    private fun toCollectCommentState(reset: Boolean = false) {
        arguments?.let {
            it.getString(MangaXStrings.ID)?.let { id  ->
                viewLifecycleOwner.lifecycleScope.launch {
                    if (reset) {
                        mVm.mComicCommentFlowPage = null
                        mAdapter?.submitData(PagingData.empty())
                    }
                    withCreated {
                        if (mVm.mComicCommentFlowPage == null) { mVm.input(BookIntent.GetComicTotalComment(id)) }
                        repeatOnLifecycle {
                            mVm.mComicCommentFlowPage?.collect { data ->
                                mAdapter?.submitData(data)
                            }
                        }
                    }
                }
            }
        }
    }
}