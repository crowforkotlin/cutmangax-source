@file:Suppress("UNUSED_ANONYMOUS_PARAMETER")

package com.crow.module_book.ui.fragment.comic.reader

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.BaseWindowSize
import com.crow.base.tools.extensions.error
import com.crow.base.tools.extensions.findCenterViewPosition
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.module_book.databinding.BookFragmentComicPageBinding
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.reader.DoublePageItem
import com.crow.module_book.model.entity.comic.reader.ReaderEvent
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.entity.comic.reader.ReaderUiState
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.adapter.comic.reader.ComicPageDoubleAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.crow.module_book.ui.viewmodel.comic.DoublePageLoader
import kotlinx.coroutines.launch
import com.crow.mangax.R as mangaR

/**
 * 双列阅读模式。
 *
 * 结构与 [ComicPageHorizontalFragment] 一致：横向 `RecyclerView` + `PagerSnapHelper`，
 * 过渡页、重试、旋转、进度恢复都走同一套 FragmentResult 协议。区别只有列表装配——
 * 每「面」放两页（[DoublePageItem]），由 [DoublePageLoader] 负责分组。
 *
 * 「首页单独显示」只在双列模式下有意义，所以这里读一次 [ReaderSetting.mDisplayFirstPageAlone]；
 * 切换该开关时 Activity 会重新 apply 本 Fragment，因此不需要在这里监听变化。
 */
class ComicPageDoubleFragment : ComicReaderFragment<BookFragmentComicPageBinding>() {

    private var mAdapter: ComicPageDoubleAdapter? = null

    private var mCurrentChapterPageID = -1

    private var mReverse: Boolean = false

    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentComicPageBinding.inflate(inflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        arguments?.let { bundle -> mReverse = bundle.getBoolean("REVERSE", false) }
        super.onCreate(savedInstanceState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = ComicPageDoubleAdapter(viewLifecycleOwner, mReverse) { uuid, isNext ->
            launchDelay(BASE_ANIM_300L) {
                mComicVm.input(BookIntent.GetComicPage(mComicVm.mPathword, uuid, isNext))
            }
        }
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onClickAreaLeft() { clickAreaAndScrollTo(false) }
    override fun onClickAreaTop() { clickAreaAndScrollTo(false) }
    override fun onClickAreaBottom() { clickAreaAndScrollTo(true) }
    override fun onClickAreaRight() { clickAreaAndScrollTo(true) }

    private fun clickAreaAndScrollTo(isPros: Boolean) {
        mBinding.pager.post {
            if (isDetached || mAdapter == null) return@post
            val position = if (isPros) {
                mBinding.pager.findCenterViewPosition() + 1
            } else {
                mBinding.pager.findCenterViewPosition() - 1
            }
            if (position >= (mAdapter?.itemCount ?: 0) || position < 0) return@post
            if (ReaderSetting.mReaderAreaAnimation) {
                mBinding.pager.smoothScrollToPosition(position)
            } else {
                mBinding.pager.scrollToPosition(position)
            }
            mBinding.pager.post {
                if (isDetached || mAdapter == null) return@post
                if (!ReaderSetting.mReaderAreaAnimation) {
                    getPosItem(position) { _, pagePos, pageId, _ -> updateUiState(pagePos, 0, pageId) }
                    mComicVm.onScroll(if (isPros) 1 else -1, position * 2, 1)
                }
            }
        }
    }

    override fun initView(savedInstanceState: Bundle?) {
        mBinding.pager.layoutManager = object : LinearLayoutManager((requireActivity() as ComicActivity), HORIZONTAL, mReverse) {
            override fun calculateExtraLayoutSpace(state: RecyclerView.State, extraLayoutSpace: IntArray) {
                super.calculateExtraLayoutSpace(state, extraLayoutSpace)
                val count = ReaderSetting.mReaderPrefetchCount * resources.displayMetrics.widthPixels
                extraLayoutSpace[0] = count
                extraLayoutSpace[1] = count
            }
        }
        PagerSnapHelper().attachToRecyclerView(mBinding.pager)
        mBinding.pager.adapter = mAdapter
    }

    @SuppressLint("SourceLockedOrientationActivity")
    override fun initListener() {

        parentFragmentManager.setFragmentResultListener(ComicActivity.ROTATE, viewLifecycleOwner) { _, _ ->
            if (mAdapter?.itemCount == 0) return@setFragmentResultListener
            // 平板/折叠屏不响应旋转按钮：请求与设备方向相反的方向会让系统把窗口信箱化
            if (BaseWindowSize.isLargeScreen(requireContext())) return@setFragmentResultListener
            requireActivity().apply {
                intent.putExtra(ComicActivity.ROTATE, true)
                getPosItem { _, pagePos, pageId, _ ->
                    updateUiState(pagePos, 0, pageId)
                    requestedOrientation = when (requestedOrientation) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    }
                }
            }
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.CHAPTER_POSITION, viewLifecycleOwner) { key, bundle ->
            val pageNumber = bundle.getInt(key)
            val positionOffset = bundle.getInt(ComicActivity.CHAPTER_POSITION_OFFSET)
            mBinding.pager.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewDetachedFromWindow(view: View) { }
                override fun onChildViewAttachedToWindow(view: View) {
                    mBinding.pager.removeOnChildAttachStateChangeListener(this)
                    if (isDetached) return
                    // 页号 → 面的下标；「首页单独显示」会改变映射，所以交给 Loader 算。
                    // pageNumber <= 0 表示这一话还没有阅读记录：必须落到第一页（下标 1），
                    // 否则下标 0 是前面那个「上一章」过渡页，看起来就是"打开先看到过渡页"。
                    val realPosition = if (pageNumber <= 0) {
                        1
                    } else {
                        DoublePageLoader.obtainDoublePosition(
                            mComicVm.mCurrentChapterPageKey,
                            mComicVm.mChapterPageList,
                            pageNumber,
                            ReaderSetting.mDisplayFirstPageAlone,
                        )
                    }
                    if (realPosition >= (mAdapter?.itemCount ?: 0) || realPosition < 0) return
                    mBinding.pager.post {
                        if (isDetached || mAdapter == null) return@post
                        mBinding.pager.scrollToPosition(realPosition)
                        mBinding.pager.post {
                            if (isDetached || mAdapter == null) return@post
                            getPosItem(realPosition) { _, pagePos, pageId, _ ->
                                updateUiState(pagePos, positionOffset, pageId)
                            }
                        }
                    }
                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.SLIDE, viewLifecycleOwner) { key, bundle ->
            if (isDetached) return@setFragmentResultListener
            val pageNumber = bundle.getInt(key)
            mBinding.pager.post(object : Runnable {
                override fun run() {
                    if ((mAdapter?.itemCount ?: 0) == 0) return
                    val realPosition = DoublePageLoader.obtainDoublePosition(
                        mComicVm.mCurrentChapterPageKey,
                        mComicVm.mChapterPageList,
                        pageNumber,
                        ReaderSetting.mDisplayFirstPageAlone,
                    )
                    if (realPosition >= (mAdapter?.itemCount ?: 0) || realPosition < 0) return
                    mBinding.pager.scrollToPosition(realPosition)
                    mBinding.pager.post {
                        if (isDetached || mAdapter == null) return@post
                        getPosItem(realPosition) { _, pagePos, pageId, _ ->
                            updateUiState(pagePos, 0, pageId)
                        }
                    }
                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.FRAGMENT_OPTION, viewLifecycleOwner) { _, bundle ->
            when (bundle.getInt(ComicActivity.EVENT, -1)) {
                ReaderEvent.OPEN_DRAWER -> mBinding.pager.stopScroll()
            }
        }

        // 进度在"滚动停下"时按最终中心位置记一次。
        //
        // 只用 dispatchNestedPreScroll 的嵌套预滚动回调会慢一拍：那个回调在滚动发生
        // **之前**取中心位置，翻过一面后记下的仍是上一面，恢复时看起来就"差一面"。
        mBinding.pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) return
                if (isDetached) return
                mBinding.pager.post {
                    if (isDetached || mAdapter == null) return@post
                    getPosItem { _, pagePos, pageId, _ -> updateUiState(pagePos, 0, pageId) }
                }
            }
        })

        mBinding.pager.setPreScrollListener { dx, _, position ->
            // onScroll 的边界判断用的是「页序号」，这里传面下标会让阈值永远差一半，
            // 表现为末尾过渡页一直停在"加载中"：乘 2 换算成该面第一页的页序号。
            mComicVm.onScroll(if (mReverse) -dx else dx, position * 2, 1)
        }

        mBinding.pager.setNestedPreScrollListener { _, _, position ->
            if (position < 0) return@setNestedPreScrollListener
            getPosItem(position) { _, pagePos, pageId, _ -> updateUiState(pagePos, 0, pageId) }
        }
    }

    override fun onPause() {
        super.onPause()
        mBinding.pager.stopScroll()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        MangaXProgressFactory.clear()
        mAdapter = null
    }

    override fun initObserver(saveInstanceState: Bundle?) {
        super.initObserver(saveInstanceState)
        mComicVm.onOutput { intent ->
            when (intent) {
                is BookIntent.GetComicPage -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            mAdapter?.submitList(
                                DoublePageLoader.obtainErrorPages(
                                    (mAdapter ?: return@doOnError).getCurrentList().toMutableList(),
                                    intent.isNext,
                                    mReverse,
                                ) ?: return@doOnError,
                            ) { }
                        }
                        .doOnSuccess {
                            if (intent.comicpage == null) mComicVm.mLoadingJob?.cancel()
                        }
                }
            }
        }

        mComicVm.mUnitPages.onCollect(this) {
            if (it == null) return@onCollect
            mAdapter?.submitList(
                DoublePageLoader.obtainDoublePages(
                    mContext,
                    mComicVm.mChapterPageList,
                    mReverse,
                    ReaderSetting.mDisplayFirstPageAlone,
                ),
            ) {
                mComicVm.mLoadingJob?.cancel()
            }
        }
    }

    private inline fun getPosItem(itemPos: Int? = null, invoke: (Int, Int, Int, Int?) -> Unit) {
        // mAdapter 在 onDestroyView 里被置空，而本函数是从 post{} / 滚动回调里调用的：
        // 换阅读模式或退出阅读器时，这些回调可能晚于视图销毁才执行，
        // 原来这里 error(...) 会直接把进程崩掉（线上日志：IllegalStateException: Adapter is null!）。
        val adapter = mAdapter ?: return
        val pager = adapter.getCurrentList()
        if (pager.size <= 4) return
        val item: Any
        var index: Int? = null
        var itemCenterPos: Int? = null
        if (itemPos == null) {
            itemCenterPos = mBinding.pager.findCenterViewPosition()
            item = pager[itemCenterPos]
            index = pager.indexOf(item)
        } else {
            item = pager[itemPos]
        }
        val chapterPageID: Int
        val chapterPagePos: Int
        when (item) {
            is ReaderPageLoading -> {
                chapterPageID = item.mChapterID
                chapterPagePos = item.mChapterPagePos
            }
            is DoublePageItem -> {
                chapterPageID = item.mChapterID
                chapterPagePos = item.mChapterPagePos
            }
            else -> { error("unknow item type!") }
        }
        invoke(index ?: 0, chapterPagePos, chapterPageID, itemCenterPos)
    }

    private fun updateUiState(pos: Int, offset: Int, chapterPageID: Int) {
        val reader = mComicVm.mChapterPageMapper[chapterPageID] ?: return
        if (mCurrentChapterPageID != chapterPageID) {
            mCurrentChapterPageID = chapterPageID
            lifecycleScope.launch {
                val chapter = reader.mChapterInfo
                FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER).post(
                    MangaXChapterEntity(
                        mBookName = reader.mComicName.orEmpty(),
                        mBookUuid = reader.mComicUuid.orEmpty(),
                        mChapterType = BookType.COMIC,
                        mChapterName = chapter.mChapterName,
                        mChapterCurrentUuid = chapter.mChapterUuid,
                        mChapterNextUuid = chapter.mNextUUID,
                        mChapterPrevUuid = chapter.mPrevUUID
                    )
                )
            }
        }
        mComicVm.updateUiState(
            ReaderUiState(
                mReaderMode = if (mReverse) {
                    ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL
                } else {
                    ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR
                },
                mReaderContent = reader,
                mChapterID = chapterPageID,
                mTotalPages = reader.mPages.size,
                mCurrentPagePos = pos,
                mCurrentPagePosOffset = offset
            )
        )
    }

    private fun onErrorComicPage() {
        toast(getString(mangaR.string.mangax_loading_error))
        BaseEvent.getSIngleInstance().setBoolean(BookInfoFragment.LOGIN_CHAPTER_HAS_BEEN_SETED, true)
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}
