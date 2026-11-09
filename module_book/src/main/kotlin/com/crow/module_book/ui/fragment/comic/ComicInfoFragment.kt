package com.crow.module_book.ui.fragment.comic

import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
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
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toJson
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
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getSpannableString
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_book.R
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.ui.adapter.comic.ComicChapterRvAdapter
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

class ComicInfoFragment : BookInfoFragment() {

    /** 缓存详情反序列化用；与写入端保持一致的宽松策略。 */
    private val bookInfoJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    /**
     * Regist FlowBus
     *
     * 2023-06-24 23:45:12 周六 下午
     */
    init {
        FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER).register(this) { chapterEntity ->
            mVm.updateBookChapterOnDB(chapterEntity)
        }
    }

    /**
     * 漫画章节Rv
     *
     * 2023-06-15 23:00:16 周四 下午
     */
    private var mAdapter: ComicChapterRvAdapter? = null

    /**
     * 显示漫画信息页面
     *
     * 2023-06-15 23:00:25 周四 下午
     */
    private fun showComicInfoPage() {
        val comicInfoPage = mVm.mComicInfoPage ?: return
        val comic = comicInfoPage.mComic ?: return

        addBookMoreSelector(comicInfoPage.mGroups)

        // 在DB中查找已读章节
        mVm.findReadedBookChapterOnDB(comic.mUuid.orEmpty(), BookType.COMIC)

        val cover = getImageUrlByProxy(comic.mCover)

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

        mBinding.author.text = getString(R.string.book_author, comic.mAuthor.joinToString { it.mName })
        mBinding.hot.text = getString(R.string.book_hot, formatHotValue(comic.mPopular))
        mBinding.update.text = getString(R.string.book_update, comic.mDatetimeUpdated)
        val status = when (comic.mStatus.mValue) {
            Status.LOADING -> getString(R.string.BookComicStatus, comic.mStatus.mDisplay).getSpannableString(ContextCompat.getColor(mContext, R.color.book_green), 3)
            Status.FINISH -> getString(R.string.BookComicStatus, comic.mStatus.mDisplay).getSpannableString(ContextCompat.getColor(mContext, R.color.book_red), 3)
            else -> ". . ."
        }.toString()
        if (mChineseConvert) {
            lifecycleScope.launch {
                mBinding.chapter.text = MangaXChineseConverter.convert(getString(R.string.book_new_chapter, comic.mLastChapter.mName))
                mBinding.status.text = MangaXChineseConverter.convert(status)
                mBinding.name.text = MangaXChineseConverter.convert(comic.mName)
                mBinding.desc.text = MangaXChineseConverter.convert(comic.mBrief.removeWhiteSpace())
                val typedValue = TypedValue()
                mContext.theme.resolveAttribute(com.google.android.material.R.attr.chipBackgroundColor, typedValue, true)
                val colorStateList = ColorStateList.valueOf(typedValue.data)
                comic.mTheme.forEach { theme ->
                    mBinding.bookInfoThemeChip.addView(Chip(mContext).also {
                        it.chipBackgroundColor = colorStateList
                        it.text = MangaXChineseConverter.convert(theme.mName)
                        it.textSize = app.px2sp(resources.getDimension(baseR.dimen.base_sp12_5))
                        it.chipStrokeWidth = app.px2dp(resources.getDimension(baseR.dimen.base_dp1))
                        it.isClickable = false
                    })
                }
            }
        } else {
            mBinding.chapter.text = getString(R.string.book_new_chapter, comic.mLastChapter.mName)
            mBinding.status.text = status
            mBinding.name.text = comic.mName
            mBinding.desc.text = comic.mBrief.removeWhiteSpace()
            comic.mTheme.forEach { theme ->
                mBinding.bookInfoThemeChip.addView(Chip(mContext).also {
                    it.text = theme.mName
                    it.textSize = app.px2sp(resources.getDimension(baseR.dimen.base_sp12_5))
                    it.chipStrokeWidth = app.px2dp(resources.getDimension(baseR.dimen.base_dp1))
                    it.isClickable = false
                })
            }
        }
    }

    /**
     * 处理添加漫画至书架 意图
     *
     * 2023-06-15 23:01:04 周四 下午
     */
    private fun processAddComicIntent(intent: BookIntent.AddComicToBookshelf) {
        intent.mViewState
            .doOnLoading { mBinding.bookInfoRefresh.autoRefreshAnimationOnly() }
            .doOnError { _, _ ->
                mBinding.bookInfoRefresh.finishRefresh(500)
                toast(getString(mangaR.string.mangax_unknow_error))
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
     * 通知章节页面 显示出来
     *
     * 2023-06-15 23:00:49 周四 下午
     */
    private fun notifyChapterPageShowNow(comicChapterResp: ComicChapterResp, isChangeGroup: Boolean?) {

        // 添加章节选择器
        addBookChapterSlector(comicChapterResp, null, isChangeGroup)

        // 开启协程 数据交给适配器去做出调整
        mAdapter?.submitList(comicChapterResp.mList)
    }

    /**
     * 处理章节
     *
     * 2023-06-15 23:01:51 周四 下午
     */
    override fun <T> showChapterPage(chapterResp: T?, invalidResp: String?, isChangeGroup: Boolean?) {
        trace("showChapterPage resp=${chapterResp?.let { it::class.java.simpleName }} " +
            "invalid=${invalidResp?.take(40)} adapter=${mAdapter != null} " +
            "adapterCount=${mAdapter?.itemCount}")
        if (chapterResp == null) {
            processChapterFailureResult(invalidResp)
            return
        }

        if (chapterResp is ComicChapterResp) {

            mBinding.bookInfoRefresh.finishRefresh(500)

            if (mBinding.comicInfoErrorTips.isVisible) { mBinding.comicInfoErrorTips.animateFadeOutInVisibility() }

            if (!mBinding.baseChild.isVisible) mBinding.baseChild.animateFadeIn()

            if (!mBinding.chapterList.isVisible) { mBinding.chapterList.animateFadeIn() }

            notifyChapterPageShowNow(chapterResp, isChangeGroup)
        }
    }

    /**
     * 下拉刷新
     *
     * 2023-06-15 23:02:55 周四 下午
     */
    override fun onRefresh() {
        // 下载页进入时只读本地，不请求详情与章节。
        if (mOfflineOnly) { mBinding.bookInfoRefresh.finishRefresh(); return }
        if (mVm.mComicInfoPage == null) {
            mVm.input(BookIntent.GetComicInfoPage(mPathword))
        }
        mVm.input(BookIntent.GetComicChapter(mPathword))
    }

    /**
     * 初始化数据
     *
     * 2023-06-15 23:01:37 周四 下午
     */
    override fun onInitData() {
        // 下载页进入时只读本地：不请求详情，因此也不会连带请求章节
        // （GetComicInfoPage 成功后会自动发 GetComicChapter，见父类实现）。
        if (mOfflineOnly) { loadCachedInfo(); return }

        mVm.input(BookIntent.GetComicInfoPage(mPathword))
    }

    /**
     * 只用本地缓存的详情渲染页面。
     *
     * 缓存由下载时写入（[ComicDownloadStore.writeInfo]）；没有缓存说明这作品是别处下载的旧数据，
     * 保持空白并提示，而不是偷偷发一次网络请求。
     */
    /**
     * 从章节名里取出话数，用于升序排列。
     *
     * 兼容「第01话」「第01話」「第12.5话」这类写法：取名称里第一个数字（含小数）。
     * 取不到数字时返回 null，排序时统一排在后面，避免把「番外」之类挤到最前。
     */
    private fun chapterOrderOf(chapterName: String): Double? =
        Regex("[0-9]+(?:\\.[0-9]+)?").find(chapterName)?.value?.toDoubleOrNull()

    private fun loadCachedInfo() {
        val uuid = ComicDownloadStore.bookUuidByPathWord(requireContext(), mPathword)
        val json = uuid?.let { ComicDownloadStore.readInfo(requireContext(), it) }
        val info = json?.let {
            runCatching { bookInfoJson.decodeFromString(ComicInfoResp.serializer(), it) }.getOrNull()
        }
        if (info == null) {
            toast(getString(R.string.book_download_detail_unavailable))
            return
        }
        mVm.applyCachedComicInfo(info)
        showComicInfoPage()

        // 章节列表只列本地已下载的话：离线时没有完整目录，把没下载的也列出来点了会失败。
        val bookUuid = uuid ?: return
        // listChapters() 返回的是文件系统遍历顺序，不是话数顺序；详情页要按第01、第02……排列，
        // 所以从章节名里取数字当排序键，解析不出来的排在最后。
        val downloaded = ComicDownloadStore.listChapters(requireContext(), bookUuid)
            .map { chapterUuid ->
                val chapterName = ComicDownloadStore.readChapterName(requireContext(), bookUuid, chapterUuid)
                    .orEmpty().ifBlank { chapterUuid }
                Triple(chapterUuid, chapterName, chapterOrderOf(chapterName))
            }
            .sortedWith(compareBy<Triple<String, String, Double?>> { it.third == null }.thenBy { it.third ?: Double.MAX_VALUE }.thenBy { it.second })
            .mapIndexed { position, (chapterUuid, chapterName, _) ->
                ComicChapterResult(
                    comicId = bookUuid,
                    comicPathWord = mPathword,
                    uuid = chapterUuid,
                    name = chapterName,
                    index = position,
                    size = ComicDownloadStore.pageCount(requireContext(), bookUuid, chapterUuid)
                )
            }
        if (downloaded.isEmpty()) {
            processChapterFailureResult(getString(R.string.book_download_local_chapters_empty))
            return
        }
        if (!mBinding.baseChild.isVisible) mBinding.baseChild.animateFadeIn()
        if (!mBinding.chapterList.isVisible) mBinding.chapterList.animateFadeIn()
        mAdapter?.submitList(downloaded)
        showComicInfoPage()
    }

    override fun onResume() {
        super.onResume()
        // 离线入口不查阅读历史：那同样是一次网络请求。
        if (!mOfflineOnly && MangaXPreferencesConfig.mCopyToken.isNotEmpty()) mVm.input(BookIntent.GetComicBrowserHistory(mPathword))
    }

    /**
     * 初始化视图
     *
     * 2023-06-15 23:03:06 周四 下午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 初始化父View
        super.initView(savedInstanceState)

        // 设置适配器
        mBinding.chapterList.adapter = mAdapter!!
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = ComicChapterRvAdapter(viewLifecycleOwner.lifecycleScope) { comic  ->
            startComicActivity(comic.name.orEmpty(), comic.comicPathWord.orEmpty(), comic.comicId.orEmpty(), comic.uuid.orEmpty(), comic.prev, comic.next)
        }
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * 初始化观察者
     *
     * 2023-06-15 23:07:45 周四 下午
     */
    override fun initObserver(saveInstanceState: Bundle?) {

        mVm.mChapterEntity.onCollect(this) { chapter ->
            if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) return@onCollect
            if (mBaseEvent.getBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED) == null && chapter != null) {
                mAdapter?.mChapterName = fixEncodingIfNeeded(chapter.mChapterName)
                mAdapter?.notifyItemRangeChanged(0, mAdapter?.itemCount ?: return@onCollect)
                toast(getString(R.string.book_readed_chapter_offline, fixEncodingIfNeeded(chapter.mChapterName)))
            }
        }

        mVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetComicChapter -> doOnBookPageChapterIntent<ComicChapterResp>(intent)
                is BookIntent.GetComicInfoPage -> doOnBookPageIntent(intent) { showComicInfoPage() }
                is BookIntent.AddComicToBookshelf -> processAddComicIntent(intent)
                is BookIntent.GetComicBrowserHistory -> {
                    intent.mViewState
                        .doOnSuccess {
                            intent.comicBrowser?.apply {
                                // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏。
                                if (mCollectId == null || mCollectId <= 0) setButtonAddToBookshelf() else setButtonRemoveFromBookshelf()
                                mAdapter?.apply {
                                    mChapterName = fixEncodingIfNeeded(mBrowse?.chapterName ?: return@doOnSuccess)
                                    mBaseEvent.setBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED, true)
                                    notifyItemRangeChanged(0, itemCount)
                                    toast(getString(R.string.book_readed_chapter, mAdapter?.mChapterName?.run { fixEncodingIfNeeded(this) }))
                                }
                            }
                         }
                }
            }
        }
    }

    /**
     * 初始化监听器
     *
     * 2023-06-15 23:08:01 周四 下午
     */
    override fun initListener() {
        super.initListener()

        // 卡片
        mBinding.bookInfoCardview.setClickListener {
            navigate(
                resId =  mangaR.id.appImageFragment,
                args = bundleOf(
                    MangaXStrings.IMAGE_URL to mVm.mComicInfoPage?.mComic?.mCover,
                    MangaXStrings.NAME to mVm.mComicInfoPage?.mComic?.mName
                )
            )
        }

        // 添加到书架
        mBinding.bookInfoAddToBookshelf.setClickListener {
            if (mVm.mComicInfoPage == null) return@setClickListener
            if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
                toast(getString(R.string.book_add_invalid))
                return@setClickListener
            }
            mVm.input(BookIntent.AddComicToBookshelf(mVm.mUuid ?: return@setClickListener, if (mBinding.bookInfoAddToBookshelf.tag == null) 1 else 0))
        }

        // 评论
        mBinding.comment.setClickListener { navigateComment() }

        // 阅读
        mBinding.bookInfoReadnow.setClickListener {
            if ((mAdapter ?: return@setClickListener).itemCount == 0 || mVm.mComicInfoPage == null) return@setClickListener
            val chapter = mVm.mChapterEntity.value
            if (chapter == null) {
                val comic = mAdapter!!.snapshot().get(0)
                val brwoser = mVm.mComicBrowser
                if (brwoser == null) {
                    startComicActivity(comic.name.orEmpty(), comic.comicPathWord.orEmpty(), comic.comicId.orEmpty(), comic.uuid.orEmpty(), comic.prev, comic.next)
                } else {
                    startComicActivity(brwoser.chapterName.orEmpty(), brwoser.pathWord.orEmpty(), brwoser.comicId.orEmpty(), brwoser.chapterId.orEmpty(), null, null)
                }
            } else {
                val pathword = mVm.mComicInfoPage?.mComic?.mPathWord ?: return@setClickListener
                startComicActivity(chapter.mChapterName, pathword, chapter.mBookUuid, chapter.mChapterCurrentUuid, chapter.mChapterPrevUuid, chapter.mChapterNextUuid)
            }
        }

        mBinding.bookInfoDownload.setClickListener {
            // The download screen fetches and stores pages itself, so it only needs the
            // comic's identity plus the group list from the detail payload. Passing the
            // id as well keeps the stored folder per comic rather than per chapter.
            val groups = mVm.mComicInfoPage?.mGroups
            val comic = mVm.mComicInfoPage?.mComic
            if (groups.isNullOrEmpty() || comic == null) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
                return@setClickListener
            }
            navigate(
                resId = mangaR.id.appComicDownloadFragment,
                args = bundleOf(
                    MangaXStrings.VALUE to toJson(
                        Download(groups, mBinding.chapterTabLayout.tabCount)
                    ),
                    "book_uuid" to comic.mUuid.orEmpty(),
                    "book_name" to comic.mName.orEmpty(),
                    "path_word" to comic.mPathWord.orEmpty()
                )
            )
        }
    }

    private fun startComicActivity(chapterName: String, pathword: String, comicUuid: String, uuid: String, prev: String?, next: String?) {
        mContext.startActivity<ComicActivity> {
            putExtra(ComicActivity.INFO, toJson(ComicActivityInfo(
                mTitle = mName,
                mSubTitle = chapterName,
                mPathword = pathword,
                mComicUuid = comicUuid,
                mChapterCurrentUuid = uuid,
                mChapterNextUuid = next.orEmpty(),
                mChapterPrevUuid = prev.orEmpty()
            )))
        }
        if (Build.VERSION.SDK_INT >= 34) {
            requireActivity().overrideActivityTransition(AppCompatActivity.OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            requireActivity().overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) mAdapter?.mChapterName = chapterName
    }

    /**
     * Lifecycle onDestoryView
     *
     * 2023-06-15 23:08:14 周四 下午
     */
    override fun onDestroyView() {
        super.onDestroyView()

        // 漫画适配器置空
        mAdapter = null
    }

    /**
     * Lifectcle onStop
     *
     * 2023-06-24 23:32:57 周六 下午
     */
    override fun onStop() {
        super.onStop()
        mBaseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED)
    }
}

/** Debug-only trace; the tag is what the device harness filters on. */
private fun trace(message: String) {
    if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxChapter", message)
}
