@file:Suppress("UNUSED_ANONYMOUS_PARAMETER")

package com.crow.module_book.ui.fragment.comic.reader

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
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
import com.crow.module_book.databinding.BookFragmentComicBinding
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.reader.ReaderEvent
import com.crow.module_book.model.entity.comic.reader.ReaderLoading
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.entity.comic.reader.ReaderUiState
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.comic_page.Content
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.adapter.comic.reader.ComicStriptRvAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.crow.module_book.ui.viewmodel.comic.StripPageLoader
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import kotlinx.coroutines.launch
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_book.ui.fragment.comic
 * @Time: 2023/6/28 0:41
 * @Author: CrowForKotlin
 * @Description: BookStripComicFragment
 * @formatter:on
 **************************/
class ComicStriptFragment : ComicReaderFragment<BookFragmentComicBinding>() {

    private var mAdapter: ComicStriptRvAdapter?  = null

    private val mWindowInsetsControllerCompat by lazy {
        WindowInsetsControllerCompat(
            requireActivity().window,
            requireActivity().window.decorView
        )
    }

    private val mBaseEvent  = BaseEvent.newInstance()

    private var mCurrentChapterPageID = -1

    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentComicBinding.inflate(inflater)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = ComicStriptRvAdapter(viewLifecycleOwner.lifecycleScope) { uuid, isNext ->
            launchDelay(BASE_ANIM_300L) { mComicVm.input(BookIntent.GetComicPage(
                mComicVm.mPathword, uuid, isNext)) }
        }
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onClickAreaTop() { clickAreaAndScrollTo(false) }
    override fun onClickAreaBottom() { clickAreaAndScrollTo(true) }
    override fun onClickAreaLeft() { clickAreaAndScrollTo(false) }
    override fun onClickAreaRight() { clickAreaAndScrollTo(true) }
    private fun clickAreaAndScrollTo(isPros: Boolean) {
        mBinding.list.post {
            when(ReaderSetting.mReaderScrollMode) {
                ComicCategories.SCROLL_CUSTOM -> {
                    if (ReaderSetting.mReaderAreaAnimation) {
                        mBinding.list.smoothScrollBy(0, if(isPros) ReaderSetting.mReaderScrollValue else -ReaderSetting.mReaderScrollValue)
                    } else {
                        mBinding.list.scrollBy(0, if(isPros) ReaderSetting.mReaderScrollValue else -ReaderSetting.mReaderScrollValue)
                    }
                }
                ComicCategories.SCROLL_HALF -> {
                    if (ReaderSetting.mReaderAreaAnimation) {
                        mBinding.list.smoothScrollBy(0, if (isPros) (mWindowHeight ?: 0) shr 1 else -((mWindowHeight ?: 0) shr 1))
                    } else {
                        mBinding.list.scrollBy(0, if (isPros) (mWindowHeight ?: 0) shr 1 else -((mWindowHeight ?: 0) shr 1))
                    }
                }
                ComicCategories.PAGE -> {
                    if (ReaderSetting.mReaderAreaAnimation) {
                        mBinding.list.smoothScrollToPosition(if (isPros) mBinding.list.findCenterViewPosition() + 1 else mBinding.list.findCenterViewPosition() - 1)
                    } else {
                        mBinding.list.scrollToPosition(if (isPros) mBinding.list.findCenterViewPosition() + 1 else mBinding.list.findCenterViewPosition() - 1)
                    }
                }
                else -> return@post
            }
            mBinding.list.post {
                if (isDetached) return@post
                if (!ReaderSetting.mReaderAreaAnimation) {
                    getPosItem { index, pagePos, pageId, currentCenterPos ->
                        val offset = ((mBinding.list.layoutManager as LinearLayoutManager).findViewByPosition(mBinding.list.findCenterViewPosition())?.top ?: 0)
                            .run { this * (mBinding.list.width.toFloat() / mBinding.list.height) }
                        updateUiState(pagePos, offset.toInt() , pageId)
                        mComicVm.onScroll(if(isPros) 1 else -1, currentCenterPos!!, 2)
                    }
                }
            }
        }
    }

    override fun initView(savedInstanceState: Bundle?) {

        // Set LayoutManager support zoom
        mBinding.list.layoutManager = object : LinearLayoutManager((requireActivity() as ComicActivity)) {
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

        // Set RvAdapter
        mBinding.list.adapter = mAdapter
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
                    val layoutManager = mBinding.list.layoutManager as LinearLayoutManager

                    when (requestedOrientation) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> {
                            val offset = layoutManager.findViewByPosition(mBinding.list.findCenterViewPosition())?.top
                                ?.run { this * (mBinding.list.width.toFloat() / mBinding.list.height) } ?: 0
                            updateUiState (pagePos, offset.toInt() , pageId)
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        }
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> {
                            val offset = layoutManager.findViewByPosition(mBinding.list.findCenterViewPosition())?.top
                                ?.run { this * (mBinding.list.height.toFloat() / mBinding.list.width) } ?: 0
                            updateUiState (pagePos, offset.toInt() , pageId)
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                        else -> {
                            val offset = layoutManager.findViewByPosition(mBinding.list.findCenterViewPosition())?.top
                                ?.run { this * (mBinding.list.width.toFloat() / mBinding.list.height) } ?: 0
                            updateUiState (pagePos, offset.toInt() , pageId)
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        }
                    }
                }
            }
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.CHAPTER_POSITION, viewLifecycleOwner) { key, bundle ->
            val position = bundle.getInt(key)
            val positionOffset = bundle.getInt(ComicActivity.CHAPTER_POSITION_OFFSET)
            mBinding.list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewDetachedFromWindow(view: View) { }
                override fun onChildViewAttachedToWindow(view: View) {
                    mBinding.list.removeOnChildAttachStateChangeListener(this)
//                    "Detached : $isDetached \t POSITION : $position \t OFFSET : $positionOffset".log()
                    if (isDetached || position >= (mAdapter?.itemCount ?: 0)) return
                    if (position == -1) {
                        mBinding.list.post {
                            if (isDetached || !isAdded || view == null) return@post
                            mBinding.list.post {
                                if (isDetached || !isAdded || view == null) return@post
                                mBinding.list.scrollBy(0, resources.getDimensionPixelSize(baseR.dimen.base_dp192))
                                getPosItem { index, pagePos, pageId, itemPos -> updateUiState(-1, positionOffset, pageId) }
                            }
                        }
                        return
                    }
                    if (mBinding.list.tag == null) {
                        mBinding.list.tag = mBinding.list
                        val realPos = StripPageLoader.obtainCurrentPos(mComicVm.mCurrentChapterPageKey, mComicVm.mChapterPageList, position)
                        mBinding.list.post {
                            if (isDetached) return@post
                            mBinding.list.scrollToPosition(realPos)
                            mBinding.list.post {
                                if (isDetached) return@post
                                (mBinding.list.layoutManager as LinearLayoutManager).apply {
                                    val itemView = findViewByPosition(mBinding.list.findCenterViewPosition())
                                    val imageView = ((itemView as FrameLayout).getChildAt(2) as SubsamplingScaleImageView)
                                    imageView.addOnImageEventListener(object : OnImageEventListener {
                                        override fun onImageLoadError(e: Throwable) { }
                                        override fun onImageLoaded() { }
                                        override fun onPreviewLoadError(e: Throwable) { }
                                        override fun onPreviewReleased() { }
                                        override fun onTileLoadError(e: Throwable) { }
                                        override fun onReady() {
                                            imageView.removeOnImageEventListener(this)
                                            if (!isAttachedToWindow || isDetached) return
                                            scrollToPositionWithOffset(realPos, positionOffset)
                                            mBinding.list.post {
                                                getPosItem(realPos) { index, pagePos, pageId, itemPos ->
                                                    updateUiState(pagePos, positionOffset, pageId)
                                                }
                                            }
                                        }
                                    })
                                    return@post
                                }
                            }
                        }
                    } else {
                        mBinding.list.post {
                            val realPos = StripPageLoader.obtainCurrentPos(mComicVm.mCurrentChapterPageKey, mComicVm.mChapterPageList, position)
                            mBinding.list.scrollToPosition(realPos)
                            mBinding.list.post {
                                if (isDetached) return@post
                                getPosItem(realPos) { index, pagePos, pageId, itemPos ->
                                    updateUiState(pagePos, positionOffset, pageId)
                                }
                            }
                        }
                    }

                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.SLIDE, this) { key, bundle ->
            if (isDetached) return@setFragmentResultListener
            mBinding.list.post(object : Runnable {
                override fun run() {
                    val pos = bundle.getInt(key)
                    if (mAdapter?.itemCount == 0) return
                    getPosItem { index, pagePos, pageId, itemPos ->
                        mBinding.list.scrollToPosition(index - pagePos + pos)
                        mBinding.list.post {
                            if (isDetached) return@post
                            val view = (mBinding.list.layoutManager as LinearLayoutManager).findViewByPosition(index)
                            updateUiState(pos, view?.top ?: 0, pageId)
                        }
                    }
                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.FRAGMENT_OPTION, viewLifecycleOwner) { key, bundle ->
            when(bundle.getInt(ComicActivity.EVENT, -1)) {
                ReaderEvent.OPEN_DRAWER -> {
                    mBinding.list.stopScroll()
                }
            }
        }

        mBinding.list.setPreScrollListener { dx, dy, position ->
            mComicVm.onScroll(dy, position, 2)
        }

        mBinding.list.setNestedPreScrollListener { dx, dy, position ->
            if (position < 0) return@setNestedPreScrollListener
            getPosItem(position) { _, pagePos, pageId, _ ->
                val top = (mBinding.list.layoutManager as LinearLayoutManager).findViewByPosition(position)?.top ?: 0
                updateUiState(pagePos, top, pageId)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        mBinding.list.stopScroll()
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
                            mAdapter?.submitList(StripPageLoader.obtainErrorPages((mAdapter ?: return@doOnError).getCurrentList().toMutableList(), intent.isNext) ?: return@doOnError) { }
                        }
                        .doOnSuccess {
                            if (intent.comicpage == null) mComicVm.mLoadingJob?.cancel()
                        }
                }
            }
        }

        mComicVm.mUnitPages.onCollect(this) {
            if (it == null) return@onCollect
            mAdapter?.submitList(StripPageLoader.obtainStripPages(mContext, mComicVm.mChapterPageList)) {
                mComicVm.mLoadingJob?.cancel()
            }
        }

//        mVM.mContent.onCollect(this) {
//            mAdapter?.submitList(it.mPages.toMutableList()) {
//                mVM.mLoadingJob?.cancel()
//            }
//        }
    }

    private inline fun getPosItem(itemPos: Int? = null, invoke: (Int, Int, Int, Int?) -> Unit) {
        // mAdapter 在 onDestroyView 里被置空，而本函数是从 post{} / 滚动回调里调用的：
        // 换阅读模式或退出阅读器时，这些回调可能晚于视图销毁才执行，
        // 原来这里 error(...) 会直接把进程崩掉（线上日志：IllegalStateException: Adapter is null!）。
        val adapter = mAdapter ?: return
        val list = adapter.getCurrentList()
        if (list.size <= 4) return
        val item: Any
        var index: Int? = null
        var itemCenterPos: Int? = null
        if (itemPos == null) {
            itemCenterPos = mBinding.list.findCenterViewPosition()
            item = list[itemCenterPos]
            index = list.indexOf(item)
        } else {
            item = list[itemPos]
        }
        val chapterPageID: Int
        val chapterPagePos: Int
        when (item) {
            is ReaderLoading -> {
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
                        mBookName = reader.mComicName,
                        mBookUuid = reader.mComicUuid,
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
                mReaderMode = ComicCategories.READER_MODE_STRIPT,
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