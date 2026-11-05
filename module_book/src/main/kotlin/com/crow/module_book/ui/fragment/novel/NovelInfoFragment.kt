
package com.crow.module_book.ui.fragment.novel

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.px2dp
import com.crow.base.tools.extensions.px2sp
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getSpannableString
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_book.R
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toDataNullable
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.module_book.model.resp.NovelCatelogueResp
import com.crow.module_book.ui.activity.NovelReaderActivity
import com.crow.module_book.ui.adapter.novel.NovelChapterRvAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

class NovelInfoFragment : BookInfoFragment() {

    /**
     * Regist FlowBus
     *
     * 2023-06-24 23:45:12 周六 下午
     */
    init {
        FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER).register(this) {
            mVm.updateBookChapterOnDB(it)
        }
    }

    /**
     * 轻小说章节Rv
     *
     * 2023-06-15 22:57:42 周四 下午
     */
    private var mAdapter: NovelChapterRvAdapter? = null

    /** Last catalogue received, kept for the chapter tap handler. */
    private var mNovelCatelogue: NovelCatelogueResp? = null

    /**
     * 显示轻小说信息页面
     *
     * 2023-06-15 22:57:28 周四 下午
     */
    private fun showNovelInfoPage() {
        val novelInfoPage = mVm.mNovelInfoPage?.mNovel ?: return
        mVm.findReadedBookChapterOnDB(novelInfoPage.mUuid.orEmpty(), BookType.NOVEL)
        val cover = getImageUrlByProxy(novelInfoPage.mCover)
        mProgressFactory = MangaXProgressFactory.createProgressListener(cover) { _, _, percentage, _, _ -> mBinding.bookInfoProgressText.text = MangaXProgressFactory.formateProgress(percentage) }
        app.imageLoader.enqueue(
            ImageRequest.Builder(mContext)
                .listener(
                    onSuccess = { _, _ ->
                        mBinding.bookInfoLoading.isInvisible = true
                        mBinding.bookInfoProgressText.isInvisible = true
                    },
                    onError = { _, _ -> mBinding.bookInfoProgressText.text = "-1%" },
                )
                .data(cover)
                .target(mBinding.bookInfoImage)
                .build()
        )
        mBinding.author.text = getString(R.string.book_author, novelInfoPage.mAuthor.joinToString { it.mName })
        mBinding.hot.text = getString(R.string.book_hot, formatHotValue(novelInfoPage.mPopular))
        mBinding.update.text = getString(R.string.book_update, novelInfoPage.mDatetimeUpdated)

        val status = when (novelInfoPage.mStatus.mValue) {
            Status.LOADING -> getString(R.string.BookComicStatus, novelInfoPage.mStatus.mDisplay).getSpannableString(ContextCompat.getColor(mContext, R.color.book_green), 3)
            Status.FINISH -> getString(R.string.BookComicStatus, novelInfoPage.mStatus.mDisplay).getSpannableString(ContextCompat.getColor(mContext, R.color.book_red), 3)
            else -> ". . ."
        }.toString()
        if (mChineseConvert) {
            lifecycleScope.launch {
                mBinding.chapter.text = MangaXChineseConverter.convert(getString(R.string.book_new_chapter, novelInfoPage.mLastChapter.mName))
                mBinding.status.text = MangaXChineseConverter.convert(status)
                mBinding.name.text = MangaXChineseConverter.convert(novelInfoPage.mName)
                mBinding.desc.text = MangaXChineseConverter.convert(novelInfoPage.mBrief.removeWhiteSpace())
                novelInfoPage.mTheme.forEach { theme ->
                    mBinding.bookInfoThemeChip.addView(Chip(mContext).also {
                        it.text = MangaXChineseConverter.convert(theme.mName)
                        it.textSize = app.px2sp(resources.getDimension(com.crow.base.R.dimen.base_sp12_5))
                        it.chipStrokeWidth = app.px2dp(resources.getDimension(com.crow.base.R.dimen.base_dp1))
                        it.isClickable = false
                    })
                }
            }
        } else {
            mBinding.chapter.text = getString(R.string.book_new_chapter, novelInfoPage.mLastChapter.mName)
            mBinding.status.text = status
                mBinding.name.text = novelInfoPage.mName
        mBinding.desc.text = novelInfoPage.mBrief.removeWhiteSpace()
        novelInfoPage.mTheme.forEach { theme ->
            mBinding.bookInfoThemeChip.addView(Chip(mContext).also {
                it.text = theme.mName
                it.textSize = app.px2sp(resources.getDimension(com.crow.base.R.dimen.base_sp12_5))
                it.chipStrokeWidth = app.px2dp(resources.getDimension(com.crow.base.R.dimen.base_dp1))
                it.isClickable = false
            })
        }
    }

        mBinding.bookInfoCardview.animateFadeIn()
    }

    /**
     * 处理添加轻小说至 书架意图
     *
     * 2023-06-15 22:57:55 周四 下午
     */
    private fun processAddNovelIntent(intent: BookIntent.AddNovelToBookshelf) {
        intent.mViewState
            .doOnLoading { mBinding.bookInfoRefresh.autoRefreshAnimationOnly() }
            .doOnError { _, _ ->
                mBinding.bookInfoRefresh.finishRefresh(500)
                toast(getString(com.crow.mangax.R.string.mangax_unknow_error))
            }
            .doOnSuccess {
                mBinding.bookInfoRefresh.finishRefresh(500)
                if (intent.isCollect == 1) {
                    toast(getString(R.string.book_add_success))
                    setButtonRemoveFromBookshelf()
                } else {
                    toast(getString(R.string.book_remove_success))
                    setButtonAddToBookshelf()
                }
            }
    }

    /**
     * 显示章节页面
     *
     * 2023-06-15 22:57:13 周四 下午
     */
    private fun notifyChapterPageShowNow(novelChapterResp: NovelChapterResp, isChangeGroup: Boolean?) {
        // 添加章节选择器
        addBookChapterSlector(null, novelChapterResp, isChangeGroup)

        // 开启协程 数据交给适配器去做出调整
        viewLifecycleOwner.lifecycleScope.launch {
            mAdapter?.doNotify(novelChapterResp.mList.toMutableList())
        }
    }

    /**
     * 初始化数据
     *
     * 2023-06-15 22:58:06 周四 下午
     */
    override fun onInitData() {

        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) mVm.input(BookIntent.GetNovelBrowserHistory(mPathword))

        if (mVm.mNovelInfoPage == null) mVm.input(BookIntent.GetNovelInfoPage(mPathword))

        // The chapter reader needs each volume's id and text address, which only the
        // catalogue carries. It is fetched up front so the first tap is instant.
        loadVolumes()
    }

    /**
     * Lists the novel's volumes, then loads the first one's chapters.
     *
     * `/volumes` answers volume metadata only (`id`, `name`, `count`); the chapters
     * live under `/volume/{id}`. The framework only ever called `/volumes`, which is
     * why the chapter list stayed empty.
     */
    private fun loadVolumes() {
        viewLifecycleOwner.lifecycleScope.launch {
            val volumes = runCatching { mVm.getVolumesOnce(mPathword).toDataNullable() }.getOrNull()
            val tree = ModelTreeCoercer.complete(volumes?.mResults, NovelChapterResp::class.java)
            val parsed = toTypeEntity<NovelChapterResp>(tree)
                ?: toTypeEntity<NovelChapterResp>(volumes?.mResults)
            val list = parsed?.mList.orEmpty()
            if (list.isEmpty()) return@launch
            mVm.input(BookIntent.GetNovelCatelogue(mPathword, list.first().id.orEmpty()))
        }
    }

    /**
     * 处理章节
     *
     * 2023-06-15 22:58:25 周四 下午
     */
    override fun <T> showChapterPage(chapterResp: T?, invalidResp: String?, isChangeGroup: Boolean?) {
        if (chapterResp == null) {
            processChapterFailureResult(invalidResp)
            return
        }

        if (chapterResp is NovelChapterResp) {

            mBinding.bookInfoRefresh.finishRefresh(500)

            if (mBinding.comicInfoErrorTips.isVisible) mBinding.comicInfoErrorTips.animateFadeOutInVisibility()

            if (!mBinding.baseChild.isVisible)  mBinding.baseChild.animateFadeIn()

            if (!mBinding.chapterList.isVisible) mBinding.chapterList.animateFadeIn()

            notifyChapterPageShowNow(chapterResp, isChangeGroup)
        }
    }

    /**
     * 刷新
     *
     * 2023-06-24 23:45:01 周六 下午
     */
    override fun onRefresh() {

        if (mVm.mNovelInfoPage == null) {
            mVm.input(BookIntent.GetNovelInfoPage(mPathword))
        }
        mVm.input(BookIntent.GetNovelChapter(mPathword))
    }

    /**
     * 初始化视图
     *
     * 2023-06-24 23:44:56 周六 下午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 初始化父View
        super.initView(savedInstanceState)


        // 设置适配器
        mBinding.chapterList.adapter = mAdapter!!
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = NovelChapterRvAdapter(viewLifecycleOwner.lifecycleScope) { novelChapter ->
            // Tapping a chapter used to show "很抱歉暂未开发完成...". A novel chapter
            // has no page API: the whole volume is one text file and each chapter is a
            // line range inside it, so the reader gets the volume id and the index.
            // The catalogue is delivered through the intent, not stored on the view
            // model, so the fragment keeps the last one it saw.
            val volume = mNovelCatelogue?.volume
            if (volume == null || volume.txtAddr.isNullOrBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
                return@NovelChapterRvAdapter
            }
            startActivity(
                Intent(mContext, NovelReaderActivity::class.java).apply {
                    putExtra(NovelReaderActivity.EXTRA_PATH_WORD, mPathword)
                    putExtra(
                        NovelReaderActivity.EXTRA_BOOK_NAME,
                        mVm.mNovelInfoPage?.mNovel?.mName.orEmpty()
                    )
                    putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, volume.id.orEmpty())
                    putExtra(NovelReaderActivity.EXTRA_CHAPTER_INDEX, novelChapter.index)
                }
            )
        }
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * 初始化观察者
     *
     * 2023-06-24 23:44:47 周六 下午
     */
    override fun initObserver(savedInstanceState: Bundle?) {
        super.initObserver(savedInstanceState)

        mVm.mChapterEntity.onCollect(this) { chapter ->
            if (mBaseEvent.getBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED) == null && chapter != null && mBaseEvent.getBoolean(
                    HIDDEN_CHANED
                ) != true) {
                toast(getString(R.string.book_readed_chapter, fixEncodingIfNeeded(chapter.mChapterName)))
                mAdapter?.mChapterName = chapter.mChapterName
                mAdapter?.notifyItemRangeChanged(0, mAdapter?.itemCount ?: return@onCollect)
            }
        }

        mVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetNovelChapter -> doOnBookPageChapterIntent<NovelChapterResp>(intent)
                is BookIntent.GetNovelInfoPage -> doOnBookPageIntent(intent) { showNovelInfoPage() }
                is BookIntent.AddNovelToBookshelf -> { processAddNovelIntent(intent) }
                is BookIntent.GetNovelCatelogue -> {
                    // Kept for the chapter tap: it needs the volume id and its text file.
                    mNovelCatelogue = intent.novelCatelogue
                }
                is BookIntent.GetNovelBrowserHistory -> {
                    intent.mViewState
                        .doOnSuccess() {
                            intent.novelBrowser!!.apply {
                                if (mCollect == null) setButtonAddToBookshelf() else setButtonRemoveFromBookshelf()
                                mAdapter?.mChapterName = mBrowse?.chapterName ?: return@doOnSuccess
                                mBaseEvent.setBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED, true)
                                mAdapter?.notifyItemRangeChanged(0, mAdapter?.itemCount ?: return@doOnSuccess)
                                toast(getString(R.string.book_readed_chapter, mAdapter?.mChapterName?.run { fixEncodingIfNeeded(this) }))
                            }
                        }
                }

            }
        }
    }

    /**
     * 初始化监听器
     *
     * 2023-06-24 23:44:28 周六 下午
     */
    override fun initListener() {
        super.initListener()

        // 封面
        mBinding.bookInfoCardview.setClickListener {
            navigate(
                resId =  com.crow.mangax.R.id.appImageFragment,
                args = bundleOf(
                    MangaXStrings.IMAGE_URL to mVm.mNovelInfoPage?.mNovel?.mCover,
                    MangaXStrings.NAME to mVm.mNovelInfoPage?.mNovel?.mName
                )
            )
        }

        // 收藏
        mBinding.bookInfoAddToBookshelf.setClickListener{
            if (mVm.mNovelInfoPage == null) return@setClickListener
            if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
                toast(getString(R.string.book_add_invalid))
                return@setClickListener
            }
            mVm.input(BookIntent.AddNovelToBookshelf(mVm.mUuid ?: return@setClickListener, if (mBinding.bookInfoAddToBookshelf.tag == null) 1 else 0))
        }

        // 评论
        mBinding.comment.setClickListener { toast(getString(com.crow.mangax.R.string.mangax_in_development)) }

        // 下载
        mBinding.bookInfoDownload.setClickListener { toast(getString(com.crow.mangax.R.string.mangax_in_development)) }

        // 开始阅读
        mBinding.bookInfoReadnow.setClickListener { toast(getString(com.crow.mangax.R.string.mangax_in_development)) }

    }

    /**
     * Lifecycle onStop
     *
     * 2023-06-24 23:33:11 周六 下午
     */
    override fun onStop() {
        super.onStop()
        mBaseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED)
    }

    /**
     * Lifecycle onDestroyView
     *
     * 2023-06-24 23:44:12 周六 下午
     */
    override fun onDestroyView() {
        super.onDestroyView()

        // 轻小说适配器置空
        mAdapter = null
    }
}