@file:Suppress("UNUSED_ANONYMOUS_PARAMETER")

package com.crow.module_book.ui.fragment.comic.reader

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.view.WindowInsetsControllerCompat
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
import com.crow.module_book.model.entity.comic.reader.ReaderEvent
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.entity.comic.reader.ReaderUiState
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.comic_page.Content
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.adapter.comic.reader.ComicPageVerticalRvAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.crow.module_book.ui.viewmodel.comic.PagerLoader
import kotlinx.coroutines.launch
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_book.ui.fragment.comic
 * @Time: 2023/6/28 0:41
 * @Author: CrowForKotlin
 * @Description: BookStripComicFragment
 * @formatter:on
 **************************/
class ComicPageVerticalFragment : ComicReaderFragment<BookFragmentComicPageBinding>() {

    private var mAdapter: ComicPageVerticalRvAdapter?  = null

    private val mWindowInsetsControllerCompat by lazy {
        WindowInsetsControllerCompat(
            requireActivity().window,
            requireActivity().window.decorView
        )
    }

    private val mBaseEvent  = BaseEvent.newInstance()

    private var mCurrentChapterPageID = -1

    private var mReverse: Boolean = false

    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentComicPageBinding.inflate(inflater)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = ComicPageVerticalRvAdapter(viewLifecycleOwner) { uuid, isNext ->
            launchDelay(BASE_ANIM_300L) { mComicVm.input(BookIntent.GetComicPage(
                mComicVm.mPathword, uuid, isNext)) }
        }
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        arguments?.let { bundle -> mReverse = bundle.getBoolean("REVERSE", false) }
        super.onCreate(savedInstanceState)
    }

    override fun onClickAreaLeft() { clickAreaAndScrollTo(false) }
    override fun onClickAreaTop() { clickAreaAndScrollTo(false) }
    override fun onClickAreaBottom() { clickAreaAndScrollTo(true) }
    override fun onClickAreaRight() { clickAreaAndScrollTo(true) }
    private fun clickAreaAndScrollTo(isPros: Boolean) {
        mBinding.pager.post {
            if (isDetached || mAdapter == null) return@post
            val position = if(mReverse) {
                if (isPros) {
                    mBinding.pager.findCenterViewPosition() + 1
                } else {
                    mBinding.pager.findCenterViewPosition() - 1
                }
            } else {
                if (isPros) {
                    mBinding.pager.findCenterViewPosition() + 1
                } else {
                    mBinding.pager.findCenterViewPosition() - 1
                }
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
                    getPosItem(position) { index, pagePos, pageId, itemPos -> updateUiState(pagePos, 0, pageId) }
                    mComicVm.onScroll(if(isPros) 1 else -1, position, 1)
                }
            }
        }
    }


    override fun initView(savedInstanceState: Bundle?) {

        mBinding.pager.layoutManager = object : LinearLayoutManager((requireActivity() as ComicActivity), VERTICAL, mReverse) {
            override fun calculateExtraLayoutSpace(
                state: RecyclerView.State,
                extraLayoutSpace: IntArray
            ) {
                super.calculateExtraLayoutSpace(state, extraLayoutSpace)
                val count = ReaderSetting.mReaderPrefetchCount * resources.displayMetrics.widthPixels
                extraLayoutSpace[0] = count
                extraLayoutSpace[1] = count
            }
        }

        PagerSnapHelper().attachToRecyclerView(mBinding.pager)

        // Set RvAdapter
        mBinding.pager.adapter = mAdapter
    }

    @SuppressLint("SourceLockedOrientationActivity")
    override fun initListener() {

        parentFragmentManager.setFragmentResultListener(ComicActivity.ROTATE, viewLifecycleOwner) { key, bundle ->
            if (mAdapter?.itemCount == 0) return@setFragmentResultListener
            // 平板/折叠屏不响应旋转按钮：请求与设备方向相反的方向会让系统把窗口信箱化
            // （窗口按请求的比例居中，两侧留黑边）。大屏用户直接转设备即可。
            if (BaseWindowSize.isLargeScreen(requireContext())) return@setFragmentResultListener
            requireActivity().apply {
                intent.putExtra(ComicActivity.ROTATE, true)
                getPosItem { index, pagePos, pageId, _ ->
                    when (requestedOrientation) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> {
                            updateUiState (pagePos, 0, pageId)
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        }
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> {
                            updateUiState (pagePos, 0, pageId)
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                        else -> {
                            updateUiState (pagePos, 0, pageId)
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        }
                    }
                }
            }
        }
        parentFragmentManager.setFragmentResultListener(ComicActivity.CHAPTER_POSITION, viewLifecycleOwner) { key, bundle ->
            val position = bundle.getInt(key)
            val positionOffset = bundle.getInt(ComicActivity.CHAPTER_POSITION_OFFSET)
            mBinding.pager.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewDetachedFromWindow(view: View) { }
                override fun onChildViewAttachedToWindow(view: View) {
                    mBinding.pager.removeOnChildAttachStateChangeListener(this)
//                    "Detached : $isDetached \t POSITION : $position \t OFFSET : $positionOffset".log()
                    if (isDetached || position >= (mAdapter?.itemCount ?: 0)) return
                    if (position == -1) {
                        mBinding.pager.post {
                            if (isDetached || !isAdded || view == null) return@post
                            mBinding.pager.post {
                                if (isDetached || !isAdded || view == null) return@post
                                mBinding.pager.scrollBy(0, if(mReverse) -resources.displayMetrics.heightPixels else resources.displayMetrics.heightPixels)
                                getPosItem { index, pagePos, pageId, itemPos -> updateUiState(-1, positionOffset, pageId) }
                            }
                        }
                        return
                    }
                    if (mBinding.pager.tag == null) {
                        mBinding.pager.tag = mBinding.pager
                        mBinding.pager.post(object : Runnable {
                            override fun run() {
                                val layoutManager = (mBinding.pager.layoutManager as LinearLayoutManager)
                                if (!layoutManager.isAttachedToWindow) return
                                layoutManager.findViewByPosition(layoutManager.findFirstVisibleItemPosition())?.apply {
                                    post {
                                        if (isDetached || mAdapter == null) return@post
                                        val realPosition = PagerLoader.obtainPagerPosition(mComicVm.mCurrentChapterPageKey, mComicVm.mChapterPageList, position)
                                        layoutManager.scrollToPosition(realPosition)
                                        mBinding.pager.post(object : Runnable {
                                            override fun run() {
                                                if (isDetached) return
                                                getPosItem(realPosition) { index, pagePos, pageId, itemPos ->
                                                    updateUiState(pagePos, positionOffset, pageId)
                                                }
                                            }
                                        })
                                    }
                                }
                            }
                        })
                    } else {
                        mBinding.pager.post(object : Runnable {
                            override fun run() {
                                mBinding.pager.scrollToPosition(position)
                                mBinding.pager.post {
                                    if (isDetached || mAdapter == null) return@post
                                    getPosItem(position) { index, pagePos, pageId, itemPos ->
                                        updateUiState(pagePos, positionOffset, pageId)
                                    }
                                }
                            }
                        })
                    }
                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.SLIDE, this) { key, bundle ->
            if (isDetached) return@setFragmentResultListener
            mBinding.pager.post(object : Runnable {
                override fun run() {
                    val pos = bundle.getInt(key)
                    if (mAdapter?.itemCount == 0) return
                    getPosItem { index, pagePos, pageId, itemPos ->
                        mBinding.pager.scrollToPosition(index - pagePos + pos)
                        mBinding.pager.post {
                            if (isDetached || mAdapter == null) return@post
                            updateUiState(pos, 0, pageId)
                        }
                    }
                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.FRAGMENT_OPTION, viewLifecycleOwner) { key, bundle ->
            when(bundle.getInt(ComicActivity.EVENT, -1)) {
                ReaderEvent.OPEN_DRAWER -> {
                    mBinding.pager.stopScroll()
                }
            }
        }

        mBinding.pager.setPreScrollListener { dx, dy, position ->
            mComicVm.onScroll(if(mReverse) -dy else dy, position, 1)
        }

        mBinding.pager.setNestedPreScrollListener { dx, dy, position ->
            if (position < 0) return@setNestedPreScrollListener
            getPosItem(position) { _, pagePos, pageId, _ ->
                updateUiState(pagePos, 0, pageId)
            }
        }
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
                            mAdapter?.submitList(PagerLoader.obtainErrorPages((mAdapter ?: return@doOnError).getCurrentList().toMutableList(), intent.isNext, mReverse) ?: return@doOnError) { }
                        }
                        .doOnSuccess {
                            if (intent.comicpage == null) mComicVm.mLoadingJob?.cancel()
                        }
                }
            }
        }

        mComicVm.mUnitPages.onCollect(this) {
            if (it == null) return@onCollect
            mAdapter?.submitList(PagerLoader.obtainPagerPages(
                mContext,
                mComicVm.mChapterPageList,
                mReverse
            ).toMutableList()) {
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
            is Content -> {
                chapterPageID = item.mChapterID
                chapterPagePos = item.mChapterPagePos + 1
            }
            else -> { error("unknow item type!") }
        }
        invoke(index ?: 0, chapterPagePos, chapterPageID, itemCenterPos)
    }

    data class Item(
        val mIndex: Int,
        val mPagePosition: Int,
        val mPageId: Int,
        val mItemPosition: Int
    )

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
                        mChapterName = chapter?.mChapterName.orEmpty(),
                        mChapterCurrentUuid = chapter?.mChapterUuid.orEmpty(),
                        mChapterNextUuid = chapter?.mNextUUID,
                        mChapterPrevUuid = chapter?.mPrevUUID
                    )
                )
            }
        }
        mComicVm.updateUiState(
            ReaderUiState(
                mReaderMode = ComicCategories.READER_MODE_PAGE_VERTICAL_TTB,
                mReaderContent =  reader,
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