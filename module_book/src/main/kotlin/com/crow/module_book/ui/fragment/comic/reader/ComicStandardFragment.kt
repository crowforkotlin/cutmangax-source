@file:Suppress("UNUSED_ANONYMOUS_PARAMETER")

package com.crow.module_book.ui.fragment.comic.reader

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.BaseWindowSize
import com.crow.base.tools.extensions.findCenterViewPosition
import com.crow.base.tools.extensions.findFisrtVisibleViewPosition
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentComicBinding
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.reader.ReaderEvent
import com.crow.module_book.model.entity.comic.reader.ReaderPrevNextInfo
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.entity.comic.reader.ReaderUiState
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.comic_page.Content
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.adapter.comic.reader.ComicStandardRvAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.crow.module_book.ui.viewmodel.comic.StandardLoader
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.crow.mangax.R as mangaR

class ComicStandardFragment : ComicReaderFragment<BookFragmentComicBinding>() {

    /**
     * 漫画RV
     *
     * 2023-09-04 21:56:28 周一 下午
     */
    private var mAdapter: ComicStandardRvAdapter? = null

    /**
     * 获取VB
     *
     * 2023-09-04 21:56:47 周一 下午
     */
    override fun getViewBinding(inflater: LayoutInflater) : BookFragmentComicBinding {
        return BookFragmentComicBinding.inflate(inflater)
    }

    override fun onClickAreaTop() { clickAreaAndScrollTo(false) }
    override fun onClickAreaLeft() { clickAreaAndScrollTo(false) }
    override fun onClickAreaRight() { clickAreaAndScrollTo(true) }
    override fun onClickAreaBottom() { clickAreaAndScrollTo(true) }
    private fun clickAreaAndScrollTo(isPros: Boolean) {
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
            else -> return
        }
        if (!ReaderSetting.mReaderAreaAnimation) {
            updateUiState()
        }
    }

    /**
     * INIT DATA
     *
     * 2024-02-16 23:30:09 周五 下午
     * @author crowforkotlin
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = ComicStandardRvAdapter(viewLifecycleOwner.lifecycleScope) { reader ->
            val isUUIDEmpty = reader.mUuid.isNullOrEmpty()
            val message = when {
                reader.mIsNext && isUUIDEmpty -> getString(R.string.book_no_next)
                !reader.mIsNext && isUUIDEmpty -> getString(R.string.book_no_prev)
                else -> null
            }
            if (reader.mUuid == null || message != null) {
                return@ComicStandardRvAdapter toast(
                    message ?: getString(
                        mangaR.string.mangax_error,
                        "uuid is null !"
                    )
                )
            }
            mComicVm.input(
                BookIntent.GetComicPage(
                    mComicVm.mPathword,
                    reader.mUuid,
                    isNext = reader.mIsNext,
                    isReloadEnable = true
                )
            )
        }
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * 初始化视图
     *
     * 2023-09-04 21:56:53 周一 下午
     */
    override fun initView(savedInstanceState: Bundle?) {
        mBinding.list.adapter = mAdapter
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
    }

    /**
     * 初始化监听器
     *
     * 2023-09-04 21:56:59 周一 下午Ø
     */
    @SuppressLint("SourceLockedOrientationActivity")
    override fun initListener() {

        parentFragmentManager.setFragmentResultListener(ComicActivity.ROTATE, viewLifecycleOwner) { key, bundle ->
            if (mAdapter?.itemCount == 0) {
                toast(getString(R.string.book_prev_val))
                return@setFragmentResultListener
            }
            // 平板/折叠屏不响应旋转按钮：请求与设备方向相反的方向会让系统把窗口信箱化
            // （窗口按请求的比例居中，两侧留黑边）。大屏用户直接转设备即可。
            if (BaseWindowSize.isLargeScreen(requireContext())) return@setFragmentResultListener
            requireActivity().apply {
                intent.putExtra(ComicActivity.ROTATE, true)
                when (requestedOrientation) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> {
                        updateUiState(isRotate = true, directionY = true)
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    }
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> {
                        updateUiState(isRotate = true, directionY = false)
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                    else -> {
                        updateUiState(isRotate = true, directionY = true)
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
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
//                    "Standard Detached : $isDetached \t POSITION : $position \t OFFSET : $positionOffset \t ${mBinding.list.tag == null}".log()
                    if (isDetached || position >= (mAdapter?.itemCount ?: 0)) return
                    if (position == -1) {
                        mBinding.list.post {
                            if (isDetached || !isAdded || view == null) return@post
                            (mBinding.list.layoutManager as LinearLayoutManager).apply {
                                if (!isAttachedToWindow) return@post
                                val firstItemView = findViewByPosition(mBinding.list.findFisrtVisibleViewPosition())
                                firstItemView?.post {
                                    if (isDetached || !isAdded || view == null) return@post
                                    if (!firstItemView.isAttachedToWindow) return@post
                                    mBinding.list.scrollBy(0, firstItemView.measuredHeight)
                                    mBinding.list.post {
                                        if (isDetached || !isAdded || view == null) return@post
                                        getPosItem { index, pagePos, pageId, itemPos -> updateUiState(-1, positionOffset, pageId) }
                                    }
                                }
                            }
                        }
                        return
                    }
                    if (mBinding.list.tag == null) {
                        mBinding.list.tag = mBinding.list
                        mBinding.list.post {
                            if (isDetached) return@post
                            mBinding.list.scrollToPosition(position)
                            mBinding.list.post {
                                if (isDetached) return@post
                                (mBinding.list.layoutManager as LinearLayoutManager).apply {
                                    val itemView = findViewByPosition(mBinding.list.findCenterViewPosition())
                                    if (!isAttachedToWindow || isDetached) return@post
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
                                            scrollToPositionWithOffset(position, positionOffset)
                                            mBinding.list.post {
                                                getPosItem(position) { index, pagePos, pageId, itemPos ->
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
                            mBinding.list.scrollToPosition(position)
                            mBinding.list.post {
                                if (isDetached) return@post
                                getPosItem(position) { index, pagePos, pageId, itemPos ->
                                    updateUiState(pagePos, positionOffset, pageId)
                                }
                            }
                        }
                    }
                }
            })
        }

        parentFragmentManager.setFragmentResultListener(ComicActivity.SLIDE, viewLifecycleOwner) { key, bundle ->
            mBinding.list.post(object : Runnable {
                override fun run() {
                    if ((mAdapter?.itemCount ?: 0) <= 2) return
                    mBinding.list.scrollToPosition(bundle.getInt(key))
                    mBinding.list.post {
                        if (isDetached) return@post
                        updateUiState()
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

        mBinding.list.setNestedPreScrollListener { _, _, position ->
            getPosItem(position) { index, pagePos, pageId, itemPos ->
                val top = (mBinding.list.layoutManager as LinearLayoutManager).findViewByPosition(position)?.top ?: 0
                updateUiState(pagePos, top, pageId)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        mBinding.list.stopScroll()
    }

    override fun initObserver(saveInstanceState: Bundle?) {

        super.initObserver(saveInstanceState)

        mComicVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetComicPage -> {
                    intent.mViewState
                        .doOnSuccess {
                            viewLifecycleScope {
                                val resp = intent.comicpage ?: return@viewLifecycleScope
                                val comic = resp.mComic
                                val chapter = resp.mChapter
                                FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER).post(
                                    MangaXChapterEntity(
                                        mBookName = comic.mName.orEmpty(),
                                        mBookUuid = comic.mUuid.orEmpty(),
                                        mChapterType = BookType.COMIC,
                                        mChapterName = chapter.mName.orEmpty(),
                                        mChapterCurrentUuid = chapter.mUuid.orEmpty(),
                                        mChapterNextUuid = chapter.mNext,
                                        mChapterPrevUuid = chapter.mPrev
                                    )
                                )
                            }
                        }
                }
            }
        }

        mComicVm.mUnitPages.onCollect(this) { pages ->
            pages?.let {
                if (it < 0) {
                    mAdapter?.submitList(StandardLoader.obtaintStandrdPages(mContext, mComicVm.mChapterPageMapper[mComicVm.mCurrentChapterPageKey] ?: return@let))
                } else {
                    mAdapter?.submitList(StandardLoader.obtaintStandrdPages(mContext, mComicVm.mChapterPageMapper[it] ?: return@let)) {
                        mBinding.list.post {
                            if (isDetached) return@post
                            updateUiState()
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        MangaXProgressFactory.clear()
        mAdapter = null
    }


    private fun onErrorComicPage() {
        toast(getString(mangaR.string.mangax_loading_error))
        BaseEvent.getSIngleInstance().setBoolean(BookInfoFragment.LOGIN_CHAPTER_HAS_BEEN_SETED, true)
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    private fun updateUiState(offset: Int = -1, pos: Int = -1, isRotate: Boolean = false, directionY: Boolean = false) {
        val list = (mAdapter ?: return).getCurrentList()
        val centerViewPos = if(pos == -1) mBinding.list.findCenterViewPosition() else pos
        val chapterId : Int = when(val item = list.first()) {
            is ReaderPrevNextInfo -> item.mChapterID
            is Content -> item.mChapterID
            else -> error("unknow view type!")
        }
        var positionOffset: Float = offset.toFloat()
        if (offset == -1) {
            positionOffset = (mBinding.list.layoutManager as LinearLayoutManager).findViewByPosition(centerViewPos)?.top?.toFloat() ?: 0f
            if (isRotate) {
                positionOffset = if (directionY) {
                    positionOffset * (mBinding.list.width / mBinding.list.height.toFloat())
                } else {
                    positionOffset * (mBinding.list.height / mBinding.list.width.toFloat())
                }
            }
        }
        val offsetInt = positionOffset.toInt()
        mComicVm.updateUiState(ReaderUiState(
            mReaderMode = ComicCategories.READER_MODE_STANDARD,
            mReaderContent = mComicVm.mChapterPageMapper[chapterId] ?: return,
            mChapterID = chapterId,
            mTotalPages = list.size - 2,
            mCurrentPagePos = centerViewPos,
            mCurrentPagePosOffset = offsetInt
        ))
    }

    private inline fun getPosItem(itemPos: Int? = null, invoke: (Int, Int, Int, Int?) -> Unit) {
        // mAdapter 在 onDestroyView 里被置空，而本函数是从 post{} / 滚动回调里调用的：
        // 换阅读模式或退出阅读器时，这些回调可能晚于视图销毁才执行，
        // 原来这里 error(...) 会直接把进程崩掉（线上日志：IllegalStateException: Adapter is null!）。
        val adapter = mAdapter ?: return
        val list = adapter.getCurrentList()
        if (list.size <= 2) return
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
            is ReaderPrevNextInfo -> {
                chapterPageID = item.mChapterID
                chapterPagePos = item.mChapterPagePos
            }
            is Content -> {
                chapterPageID = item.mChapterID
                chapterPagePos = item.mChapterPagePos + 1
            }
            else -> {
                error("unknow item type!")
            }
        }
        invoke(index ?: 0, chapterPagePos, chapterPageID, itemCenterPos)
    }

    private fun updateUiState(pos: Int, offset: Int, chapterPageID: Int) {
        val reader = mComicVm.mChapterPageMapper[chapterPageID] ?: return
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
}