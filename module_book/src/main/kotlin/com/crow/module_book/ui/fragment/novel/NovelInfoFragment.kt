
package com.crow.module_book.ui.fragment.novel

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.isGone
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
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toDataNullable
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.model.resp.novel_catelogue.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import com.crow.module_book.ui.activity.NovelReaderActivity
import com.crow.module_book.ui.adapter.novel.NovelChapterRvAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

class NovelInfoFragment : BookInfoFragment() {

    /** 序列化卷信息写入缓存；忽略未知字段，避免服务端加字段时写失败。 */
    private val volumeJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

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

    /** 章节目录（即卷列表）；每项自带卷 id，供点击阅读与下载使用。 */
    private var mVolumes: List<NovelChapterResult> = emptyList()

    /**
     * 显示轻小说信息页面
     *
     * 2023-06-15 22:57:28 周四 下午
     */
    private fun showNovelInfoPage() {
        val novelInfoPage = mVm.mNovelInfoPage?.mNovel ?: return
        // 访问详情时也补齐旧下载的作品信息，不重新下载卷正文。
        val context = requireContext().applicationContext
        val pathword = mPathword
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            NovelDownloadStore.writeBookInfo(context, pathword, novelInfoPage.mName, novelInfoPage.mCover)
        }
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
        // 章节列表本身就来自 /volumes（GetNovelInfoPage 成功后会发 GetNovelChapter）。
        // 原先这里再单独请求一次 /volumes 并去取目录，两条并发请求会撞服务端限流，
        // 先弹一次「加载失败」再被成功结果覆盖，表现为错误提示一闪而过。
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


            // 记录下来供「开始阅读」「下载」使用：首项即第一卷。
            mVolumes = chapterResp.mList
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
            // 章节列表就是卷列表：每项自带卷 id，阅读器再用它去取本卷正文并按
            // novelChapter.index 定位到该卷内的章节，所以这里不需要预取的目录。
            val volumeId = novelChapter.id.orEmpty()
            if (volumeId.isBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
                return@NovelChapterRvAdapter
            }
            openReader(volumeId, novelChapter.index)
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
                is BookIntent.GetNovelBrowserHistory -> {
                    intent.mViewState
                        .doOnSuccess() {
                            intent.novelBrowser!!.apply {
                                // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏。
                                if (mCollect == null || mCollect <= 0) setButtonAddToBookshelf() else setButtonRemoveFromBookshelf()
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
        // 本页由 NovelActivity 直接托管，那里没有 NavController（轻小说详情不走导航图，
        // 见 NovelActivity 的类注释）。直接调 navigate() 会抛 "does not have a NavController set"，
        // 所以这里先确认有控制器再跳，没有就提示。
        mBinding.bookInfoCardview.setClickListener {
            val nav = runCatching { androidx.navigation.fragment.NavHostFragment.findNavController(this) }.getOrNull()
            if (nav == null) {
                toast(getString(R.string.book_cover_preview_unavailable))
                return@setClickListener
            }
            nav.navigate(
                com.crow.mangax.R.id.appImageFragment,
                bundleOf(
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

        // 小说评论：服务端已关闭（/api/v3/comments?book_id= 返回 210「評論功能關閉」，
        // /api/v3/bookcomments 返回 500），因此直接隐藏入口，不留一个点了没反应的按钮。
        // book_fragment.xml 与漫画详情页共用，所以在页面内隐藏而不是删布局节点；
        // diver_comment 是该按钮左侧的分隔线，一并隐藏，避免留下孤立竖线。
        mBinding.comment.isGone = true
        mBinding.diverComment.isGone = true

        // 下载
        mBinding.bookInfoDownload.setClickListener { downloadCurrentVolume() }

        // 开始阅读
        mBinding.bookInfoReadnow.setClickListener { startReading() }

    }

    /**
     * 下载第一卷整卷正文到本地，供离线阅读。
     *
     * 下载粒度是卷：服务端一个卷就是一个正文文件，阅读器按每章行区间切片，
     * 所以整卷存下来即可覆盖该卷所有章节。正文地址只在章节目录（`/volume/{id}`）里，
     * 点击时按需取一次，不在进入页面时预取。
     */
    private fun downloadCurrentVolume() {
        val volumeId = mVolumes.firstOrNull()?.id.orEmpty()
        if (volumeId.isBlank()) {
            toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
            return
        }

        if (NovelDownloadStore.isDownloaded(mContext, mPathword, volumeId)) {
            // 已缓存时再点视为删除，避免重复下载占空间。
            NovelDownloadStore.delete(mContext, mPathword, volumeId)
            toast(getString(R.string.book_download_removed))
            return
        }

        toast(getString(R.string.book_download_started))
        viewLifecycleOwner.lifecycleScope.launch {
            val catalogue = runCatching { mVm.getCatalogueOnce(mPathword, volumeId).toDataNullable() }.getOrNull()
            val volume = catalogue?.mResults?.volume
            val address = volume?.txtAddr.orEmpty()
            if (volume == null || address.isBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                return@launch
            }
            // 正文在 CDN 上，用与阅读器相同的取文本通道，编码回退逻辑一致。
            val (text, reason) = withContext(Dispatchers.IO) {
                ComicDownloader(mContext.applicationContext).fetchTextResult(address)
            }
            if (text.isNullOrEmpty()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxNovel", "download failed: $reason")
                return@launch
            }
            val context = requireContext().applicationContext
            val pathword = mPathword
            val book = mVm.mNovelInfoPage?.mNovel
            val saved = withContext(Dispatchers.IO) {
                if (book != null) NovelDownloadStore.writeBookInfo(context, pathword, book.mName, book.mCover)
                NovelDownloadStore.save(
                    context = context,
                    pathword = pathword,
                    volumeId = volumeId,
                    text = text,
                    meta = volumeJson.encodeToString(Volume.serializer(), volume)
                )
            }
            toast(getString(if (saved) R.string.book_download_success else com.crow.mangax.R.string.mangax_unknow_error))
        }
    }

    /**
     * 从第一卷第一章开始阅读。
     *
     * 章节列表就是卷列表，每项自带卷 id；阅读器再用该 id 去取本卷正文。
     */
    private fun startReading() {
        val volume = mVolumes.firstOrNull()
        if (volume?.id.isNullOrBlank()) {
            toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
            return
        }
        openReader(volume!!.id.orEmpty(), 0)
    }

    /** 打开阅读器。 */
    private fun openReader(volumeId: String, chapterIndex: Int) {
        startActivity(
            Intent(mContext, NovelReaderActivity::class.java).apply {
                putExtra(NovelReaderActivity.EXTRA_PATH_WORD, mPathword)
                putExtra(NovelReaderActivity.EXTRA_BOOK_NAME, mVm.mNovelInfoPage?.mNovel?.mName.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, volumeId)
                putExtra(NovelReaderActivity.EXTRA_CHAPTER_INDEX, chapterIndex)
            }
        )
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
