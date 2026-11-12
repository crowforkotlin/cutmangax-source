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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.viewbinding.ViewBinding
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.ui.compose.CommentSheet
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.ui.adapter.comic.ComicTotalCommentRvAdapter
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

class BookInfoCommentBottomFragment : BaseMviBottomSheetDialogFragment<ViewBinding>() {

    private val mVm by viewModel<BookViewModel>()

    private var mUuid: String? = null

    /** 标题 / 副标题（书名） */
    private var mTitle by mutableStateOf("")
    private var mSubtitle by mutableStateOf<String?>(null)

    /** 下拉刷新状态 */
    private var mIsRefreshing by mutableStateOf(true)

    /** 输入框内容与发送按钮可用性 */
    private var mInput by mutableStateOf("")
    private var mSubmitEnabled by mutableStateOf(true)

    /** 根视图是 ComposeView：评论列表与输入框都由 Compose 渲染 */
    private lateinit var mComposeRoot: ComposeView

    override fun getViewBinding(inflater: LayoutInflater): ViewBinding {
        mComposeRoot = ComposeView(inflater.context)
        return object : ViewBinding {
            override fun getRoot(): View = mComposeRoot
        }
    }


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
                        .doOnError { _, _ -> mIsRefreshing = false }
                        .doOnSuccess {
                            mIsRefreshing = false
                            intent.resp?.let {
                                val total = it.mTotal ?: 0
                                if (arguments == null) { arguments = bundleOf("total" to total) }
                                else requireArguments().putInt("total", total)
                                mTitle = getString(R.string.book_comment_comic_title_count, total)
                            }
                        }
                }
                is BookIntent.SubmitComicTotalComment -> {
                    intent.mViewState
                        .doOnLoading { mSubmitEnabled = false }
                        .doOnError { _, _ ->
                            mIsRefreshing = false
                            mSubmitEnabled = true
                            toast(getString(mangaR.string.mangax_loading_error))
                        }
                        .doOnSuccess {
                            mIsRefreshing = false
                            mSubmitEnabled = true
                            mInput = ""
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
        // 输入、刷新、关闭都由 Compose 侧回调进来
    }

    /** 关闭：先收键盘再 dismiss */
    private fun closeSheet() {
        (requireActivity().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).apply {
            if (isAcceptingText) hideSoftInputFromWindow(mComposeRoot.windowToken, 0)
        }
        dismiss()
    }

    /** 下拉刷新：重建分页源 */
    private fun refreshComments() {
        mIsRefreshing = true
        toCollectCommentState(true)
    }

    /** 发送评论：校验与原实现一致 */
    private fun submitComment() {
        val text = mInput
        when {
            MangaXPreferencesConfig.mCopyToken.isEmpty() ->
                toast(getString(com.crow.mangax.R.string.mangax_token_error_relogin))
            text.isEmpty() || text.isAllWhiteSpace() ->
                toast(getString(R.string.book_comment_edit_not_empty))
            text.length > 200 ->
                toast(getString(R.string.book_comment_edit_length_invalid))
            else -> mVm.input(BookIntent.SubmitComicTotalComment(mUuid.orEmpty(), text))
        }
    }

    override fun initView(bundle: Bundle?) {
        mIsRefreshing = true

        arguments?.let {
            mTitle = getString(R.string.book_comment_comic_title_count, it.getInt("total", 0))
            it.getString(MangaXStrings.NAME)?.let { title ->
                lifecycleScope.tryConvert(title) { converted -> mSubtitle = converted }
            }
        }

        mComposeRoot.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mComposeRoot.setContent {
            MangaXTheme {
                CommentSheetHost()
            }
        }
    }

    /** 评论列表宿主：分页数据在这里收集，输入与刷新状态交给 CommentSheet */
    @Composable
    private fun CommentSheetHost() {
        val pager = mVm.mComicCommentFlowPage
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val comments = pager.collectAsLazyPagingItems()
        CommentSheet(
            title = mTitle,
            subtitle = mSubtitle,
            isRefreshing = mIsRefreshing,
            comments = comments,
            input = mInput,
            submitEnabled = mSubmitEnabled,
            onInputChange = { mInput = it },
            onSubmit = { submitComment() },
            onClose = { closeSheet() },
            onRefresh = { refreshComments() },
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
    }

    private fun toCollectCommentState(reset: Boolean = false) {
        arguments?.let {
            it.getString(MangaXStrings.ID)?.let { id ->
                viewLifecycleOwner.lifecycleScope.launch {
                    if (reset) mVm.mComicCommentFlowPage = null
                    withCreated {
                        // 分页流由 Compose 侧的 collectAsLazyPagingItems 收集
                        if (mVm.mComicCommentFlowPage == null) mVm.input(BookIntent.GetComicTotalComment(id))
                    }
                }
            }
        }
    }
}