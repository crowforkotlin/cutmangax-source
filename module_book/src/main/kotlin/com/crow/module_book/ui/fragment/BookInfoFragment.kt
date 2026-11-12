@file:Suppress("FunctionName", "NonAsciiCharacters")

package com.crow.module_book.ui.fragment

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.os.bundleOf
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.ui.compose.BookActionRow
import com.crow.module_book.ui.compose.BookActionState
import com.crow.module_book.ui.compose.BookCoverCard
import com.crow.module_book.ui.compose.BookCoverState
import com.crow.module_book.ui.compose.BookDescBlock
import com.crow.module_book.ui.compose.BookDescState
import com.crow.module_book.ui.compose.BookInfoErrorTips
import com.crow.module_book.ui.compose.BookInfoTopBar
import com.crow.module_book.ui.compose.BookMetaBlock
import com.crow.module_book.ui.compose.BookMetaState
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.OnTabSelectedListener
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR
import com.crow.module_book.ui.compose.BookTabRow

/**
 * 漫画 / 小说详情页的公共部分。
 *
 * 两页的主体结构相同（封面、元信息、操作按钮、章节列表），差异只在按钮与章节适配器。
 * 这里把 binding 类型开放给子类，公共逻辑只通过 [BookInfoViews] 访问视图：
 * 基类不必知道自己在哪份布局上，两份布局才能各自演化。
 *
 * 封面、元信息、操作按钮、简介四块已经是 Compose 渲染，页面侧只维护四个状态对象；
 * 剩下的 TabLayout、下拉刷新、章节 RecyclerView 仍是 XML 控件（下一步再迁）。
 */
@SuppressLint("RestrictedApi")
abstract class BookInfoFragment<VB : ViewBinding> : BaseMviFragment<VB>() {

    companion object {
        const val LOGIN_CHAPTER_HAS_BEEN_SETED = "LOGIN_CHAPTER_HAS_BEEN_SETED"
        const val HIDDEN_CHANED = "HIDDEN_CHANGED"
    }

    /** 基类要操作的视图，由子类按自己的布局提供；必须是 get()，不能缓存（binding 会随 View 重建失效）。 */
    protected abstract val mViews: BookInfoViews

    /**
     * 元信息块的显示内容。
     *
     * 用 Compose 的 MutableState 而不是普通字段：子类改完这里，ComposeView 会自动重组，
     * 不需要再持有 TextView 引用逐个 setText。
     */
    protected var mMetaState by mutableStateOf(BookMetaState())

    /** 封面卡片的显示内容；加载进度与失败状态由 BookCoverCard 自己维护，这里只给 URL */
    protected var mCoverState by mutableStateOf(BookCoverState())

    /** 主题标签与简介的显示内容 */
    protected var mDescState by mutableStateOf(BookDescState())

    /** 操作按钮行的显示内容（是否已收藏、是否有评论入口） */
    protected var mActionState by mutableStateOf(BookActionState())

    /** 顶栏书名；简繁转换后由子类改写 */
    protected var mTitle by mutableStateOf("")

    /** 章节失败提示文案；可见性仍由 View 层的淡入淡出控制 */
    protected var mErrorText by mutableStateOf("")

    /**
     * 详情页字号倍率。
     *
     * XML 控件的倍率由 `MangaXUiScale.apply` 遍历视图树结算，Compose 块不在那棵树里，
     * 只能自己乘。小说页从未应用过这个倍率（旧布局同样没有），所以默认 1f，由漫画页覆盖。
     */
    protected open val mDetailFontScale: Float get() = 1f

    /** 小说页没有评论入口：服务端已关闭该功能，旧布局靠运行时 isGone 隐藏 */
    protected open val mShowCommentEntry: Boolean get() = false

    /** 书架VM */
    protected val mVm by viewModel<BookViewModel>()

    private var mCommentFragment: BottomSheetDialogFragment? = null

    /** 漫画点击实体 */
    protected val mPathword: String by lazy {
        arguments?.getString(MangaXStrings.PATH_WORD) ?: run {
            toast(getString(mangaR.string.mangax_unknow_error))
            navigateBack()
            ""
        }
    }

    /** 漫画点击实体 */
    protected val mName: String by lazy {
        arguments?.getString(MangaXStrings.NAME) ?: run {
            toast(getString(mangaR.string.mangax_unknow_error))
            navigateBack()
            ""
        }
    }

    /**
     * 只读本地缓存，不发网络请求。
     *
     * 由下载管理页传入 [MangaXStrings.OFFLINE_ONLY]；其它入口不传，行为不变。
     * 详情与章节都跳过请求后，页面展示的是"作品信息为空 + 章节为空"，
     * 所以下载页进入时同时把已知的书名写进 [MangaXStrings.NAME]，至少标题正确。
     */
    protected val mOfflineOnly: Boolean by lazy {
        arguments?.getBoolean(MangaXStrings.OFFLINE_ONLY, false) == true
    }

    /** 是否添加选项卡 */
    protected var mIsTabAlreadyAdded = false
    protected var mIsMoreTabAlreadyAdded = false

    /** BaseEvent 单例 */
    /** 分组选择器的标签与 pathword（Compose 渲染） */
    protected var mMoreTabLabels by mutableStateOf<List<String>>(emptyList())
    private var mMoreTabPathWords by mutableStateOf<List<String>>(emptyList())
    protected var mMoreTabSelected by mutableStateOf(0)

    /** 章节分段选择器的标签（1-100 / 101-200 ...） */
    protected var mChapterTabLabels by mutableStateOf<List<String>>(emptyList())
    protected var mChapterTabSelected by mutableStateOf(0)

    /** 章节分段数量：子类下载逻辑要用 */
    protected val chapterTabCount: Int get() = mChapterTabLabels.size
    protected val mBaseEvent = BaseEvent.getSIngleInstance()

    /** 是否已收藏；原实现存在按钮的 tag 上，现在以状态为准 */
    protected val isCollected: Boolean get() = mActionState.isCollected

    /** 添加章节选择器 */
    protected fun addBookMoreSelector(groups: Map<String, Group>?) {
        if (groups == null) {
            mViews.moreTabLayout.isGone = true
            return
        }
        // 只在第一次填充：后续切分组时 TabLayout 原本会保留已添加的标签
        if (mIsMoreTabAlreadyAdded) return
        mMoreTabPathWords = groups.values.map { it.mPathWord }
        mMoreTabLabels = groups.values.map { it.mName }
        mMoreTabSelected = 0
        mIsMoreTabAlreadyAdded = true
        mViews.moreTabLayout.animateFadeIn(BASE_ANIM_300L)
        // 分组名可能是繁体：逐条转换后替换显示文案
        groups.values.forEachIndexed { index, group ->
            lifecycleScope.tryConvert(group.mName) { converted ->
                mMoreTabLabels = mMoreTabLabels.toMutableList().also { it[index] = converted }
            }
        }
    }

    /** 添加章节选择器 */
    protected fun addBookChapterSlector(comicChapterResp: ComicChapterResp?, novelChapterResp: NovelChapterResp?, isChangeGroup: Boolean?) {

        if (isChangeGroup == true) {
            mIsTabAlreadyAdded = false
            mChapterTabLabels = emptyList()
        }

        // 计算分段个数，使用向上取整的方式
        val tabItemCount = ((comicChapterResp?.mTotal?.plus(99) ?: novelChapterResp?.mTotal?.plus(99)) ?: return run {
            if (mViews.chapterTabLayout.isVisible) {
                mViews.chapterTabLayout.animateFadeOutGone()
            }
        }) / 100

        if (!mIsTabAlreadyAdded) {
            if (tabItemCount > 1) {
                mChapterTabLabels = List(tabItemCount) { index ->
                    if (index == 0) "1-100" else "${index * 100 + 1}-${index * 100 + 100}"
                }
                mChapterTabSelected = 0
                mViews.chapterTabLayout.animateFadeIn(BASE_ANIM_300L)
            } else if (mViews.chapterTabLayout.isVisible) {
                mViews.chapterTabLayout.animateFadeOutGone()
            }
            mIsTabAlreadyAdded = true
        }
    }

    /**
     * 书页内容意图处理
     * @param intent 意图
     * @param onResult 交给子类处理View
     */
    protected fun doOnBookPageIntent(intent: BookIntent, onResult: Runnable) {
        intent.mViewState

            // 发生错误 取消动画 退出界面 提示
            .doOnError { _, _ -> toast(getString(mangaR.string.mangax_loading_error)) }

            // 显示书页内容 根据意图类型 再次发送获取章节意图的请求
            .doOnSuccess {
                onResult.run()
                if (intent is BookIntent.GetComicInfoPage) mVm.input(BookIntent.GetComicChapter(intent.pathword))
                else if (intent is BookIntent.GetNovelInfoPage) mVm.input(BookIntent.GetNovelChapter(intent.pathword))
            }

    }

    /**
     * 书页章节意图处理
     * @param T 类型
     * @param intent 意图
     */
    protected fun<T> doOnBookPageChapterIntent(intent: BookIntent) {
        intent.mViewState
            .doOnError { _, _ ->
                mViews.moreTabLayout.isEnabled = true
                mViews.chapterTabLayout.isEnabled = true
                if (mViews.bookInfoRefresh.isRefreshing) mViews.bookInfoRefresh.finishRefresh()
                if (mViews.chapterCount == 0) {
                    if (mViews.baseChild.isVisible) mViews.baseChild.animateFadeOutInVisibility()
                }
                if (mViews.bookInfoRefresh.isRefreshing) processChapterErrorResult(intent.invalidRespOf())
                mViews.bookInfoRefresh.finishRefresh()
                launchDelay(300L) {
                    processChapterErrorResult(intent.invalidRespOf())
                }
            }
            .doOnSuccess {
                mViews.moreTabLayout.isEnabled = true
                mViews.chapterTabLayout.isEnabled = true
                if (mViews.bookInfoRefresh.isRefreshing) mViews.bookInfoRefresh.finishRefresh()
                when(intent) {
                    is BookIntent.GetComicChapter -> showChapterPage(intent.comicChapter, intent.invalidResp, intent.isChangeGroup)
                    is BookIntent.GetNovelChapter -> showChapterPage(intent.novelChapter, intent.invalidResp, null)
                    else -> {}
                }
            }
    }

    /**
     * 说明章节列表为什么是空的。
     *
     * 提示语不能写死：code 210 同时覆盖"请求过于频繁"和"作品已下架/已合并"两种情况，
     * 只有服务端返回的 msg 能区分。调用方拿到原因就把它显示出来，
     * 否则用户看到的永远是一句和服务端解释对不上的通用失败。
     */
    private fun processChapterErrorResult(reason: String? = null) {
        if (!reason.isNullOrBlank()) {
            mErrorText = reason
        }
        if (!mViews.comicInfoErrorTips.isVisible) {
            mViews.comicInfoErrorTips.animateFadeIn()
            mViews.chapterList.animateFadeOutInVisibility()
        } else mViews.comicInfoErrorTips.animateFadeIn()
    }

    /**
     * 处理章节失败的结果
     * @param invalidResp 失败的结果
     */
    protected fun processChapterFailureResult(invalidResp: String?) {
        if (mViews.bookInfoRefresh.isRefreshing) mBinding.root.showSnackBar(invalidResp ?: getString(mangaR.string.mangax_unknow_error))
        else {
            mViews.bookInfoRefresh.finishRefresh()
            mViews.comicInfoErrorTips.animateFadeIn()
            mBinding.root.showSnackBar(invalidResp ?: getString(mangaR.string.mangax_unknow_error))
        }
    }

    /**
     * 设置AddToBookshelf按钮
     */
    protected fun setButtonAddToBookshelf() {
        mActionState = mActionState.copy(isCollected = false)
    }

    /**
     * 设置RemoveFromBookshelf按钮
     */
    protected fun setButtonRemoveFromBookshelf() {
        mActionState = mActionState.copy(isCollected = true)
    }

    protected fun navigateComment() {
        val uuid = mVm.mUuid ?: return run { toast(getString(mangaR.string.mangax_loading_error)) }
        if (mCommentFragment == null) {
            mCommentFragment = BookInfoCommentBottomFragment().apply { arguments = bundleOf(MangaXStrings.NAME to mName, MangaXStrings.ID to uuid) }
        }
        mCommentFragment?.apply {
            if (!this.isAdded) {
                show(this@BookInfoFragment.childFragmentManager, null)
            }
        }
    }

    /**
     * 封面点击。
     *
     * 两页的跳转方式不同（漫画走导航图，小说所在 Activity 没有 NavController），
     * 所以由子类实现；Compose 里不能直接调这些 Fragment 扩展。
     */
    protected open fun onCoverClick() {}

    /** 收藏 / 取消收藏 */
    protected open fun onCollectClick() {}

    /** 下载 */
    protected open fun onDownloadClick() {}

    /** 评论 */
    protected open fun onCommentClick() {}

    /** 立即阅读 */
    protected open fun onReadNowClick() {}

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top)
            mViews.chapterList.updatePadding(bottom = insets.bottom)
        }

        // 设置刷新时不允许列表滚动
        mViews.bookInfoRefresh.setDisableContentWhenRefresh(true)

        val more = ". . ."
        // 只填占位字段：readChapter（"继续阅读 xxx"）由本地数据库 / 服务端历史按优先级写入，
        // 这里如果一起重置，二次进入或视图重建时会把已经读到的进度抹回"开始阅读"。
        mActionState = mActionState.copy(showComment = mShowCommentEntry)
        mDescState = BookDescState(desc = more)
        mTitle = mName

        // 顶栏与失败提示也是 Compose 渲染：书名 / 提示文案都只改状态，不再 findViewById + setText
        mViews.bookInfoTopBar.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mViews.bookInfoTopBar.setContent {
            MangaXTheme {
                BookInfoTopBar(title = mTitle, onBack = { navigateBack() })
            }
        }

        // 章节接口失败但没带原因时，显示这个默认文案
        mErrorText = getString(mangaR.string.mangax_loading_error_need_refresh)
        mViews.comicInfoErrorTips.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mViews.comicInfoErrorTips.setContent {
            MangaXTheme {
                BookInfoErrorTips(text = mErrorText)
            }
        }

        // 四块内容都是 Compose 渲染：这里只挂渲染入口，子类拿到数据后改状态即可。
        // 回调统一转调本类的 open 方法，Compose 函数本身不接触 Fragment 扩展
        // （navigate / toast / navigateBack 都是 Fragment 的扩展，在 @Composable 里没有接收者）。
        mViews.bookInfoCover.setContent {
            MangaXTheme {
                BookCoverCard(
                    state = mCoverState,
                    onClick = { onCoverClick() },
                    fontScale = mDetailFontScale,
                )
            }
        }

        mViews.bookInfoMeta.setContent {
            MangaXTheme {
                BookMetaBlock(mMetaState)
            }
        }

        mViews.bookInfoActions.setContent {
            MangaXTheme {
                BookActionRow(
                    state = mActionState,
                    onCollect = { onCollectClick() },
                    onDownload = { onDownloadClick() },
                    onComment = { onCommentClick() },
                    onReadNow = { onReadNowClick() },
                    fontScale = mDetailFontScale,
                )
            }
        }

        mViews.bookInfoDesc.setContent {
            MangaXTheme {
                BookDescBlock(state = mDescState, fontScale = mDetailFontScale)
            }
        }

        // 元信息块先填占位文案：子类拿到详情后只改 mMetaState，不再逐个 TextView 赋值
        mMetaState = BookMetaState(
            status = getString(R.string.BookComicStatus, more),
            author = getString(R.string.book_author, more),
            hot = getString(R.string.book_hot, more),
            update = getString(R.string.book_update, more),
            chapter = getString(R.string.book_new_chapter, more),
        )
    }

    /** 处理章节结果
     *
     * @param T 章节类型？ 漫画 轻小说
     * @param chapterResp 成功返回章节的数据
     * @param invalidResp 失败的结果
     **/
    abstract fun<T> showChapterPage(chapterResp: T?, invalidResp: String?, isChangeGroup: Boolean?)

    /** 下拉刷新 */
    abstract fun onRefresh()

    /** 初始化数据 */
    abstract fun onInitData()

    /** 父类初始化数据 */
    override fun initData(savedInstanceState: Bundle?) {

        onInitData()
    }

    /** 初始化监听器 */
    override fun initListener() {

        // 返回按钮在 Compose 顶栏里，回调直接走 navigateBack()，不再需要在这里挂点击

        // 两个选择器都改成 Compose：这里挂渲染入口，点击回调走下面的方法
        mViews.moreTabLayout.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mViews.moreTabLayout.setContent {
            MangaXTheme {
                BookTabRow(
                    labels = mMoreTabLabels,
                    selectedIndex = mMoreTabSelected,
                    onSelect = { onMoreTabSelected(it) },
                )
            }
        }
        mViews.chapterTabLayout.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mViews.chapterTabLayout.setContent {
            MangaXTheme {
                BookTabRow(
                    labels = mChapterTabLabels,
                    selectedIndex = mChapterTabSelected,
                    onSelect = { onChapterTabSelected(it) },
                )
            }
        }

        // 刷新
        mViews.bookInfoRefresh.setOnRefreshListener { mBaseEvent.interval { onRefresh() } ?: mViews.bookInfoRefresh.finishRefresh() }
    }

    /** 分组选择器选中：换分组要清空分段、重算分页位置并重新请求章节 */
    protected fun onMoreTabSelected(index: Int) {
        mBaseEvent.interval {
            if (!mIsMoreTabAlreadyAdded) return@interval
            val pathWord = mMoreTabPathWords.getOrNull(index) ?: return@interval
            mMoreTabSelected = index
            mViews.moreTabLayout.isEnabled = false
            mViews.bookInfoRefresh.autoRefreshAnimationOnly()
            mVm.reCountPos(index)
            mVm.input(BookIntent.GetComicChapter(mPathword, pathWord, 0, true))
        }
    }

    /** 章节分段选中：0-100 话 / 101-200 话 */
    protected fun onChapterTabSelected(index: Int) {
        mBaseEvent.interval {
            if (!mIsTabAlreadyAdded) return@interval
            mChapterTabSelected = index
            mViews.chapterTabLayout.isEnabled = false
            mViews.bookInfoRefresh.autoRefreshAnimationOnly()
            mVm.reCountPos(index)
            mVm.input(BookIntent.GetComicChapter(mPathword))
        }
    }

    /** Lifecycle onDestoryView */
    override fun onDestroyView() {
        mCommentFragment = null
        // 设置成false是因为 当View重新创建的时候 可以重新添加章节选择器
        mIsTabAlreadyAdded = false
        mIsMoreTabAlreadyAdded = false
        mMoreTabSelected = 0
        mChapterTabSelected = 0

        mBaseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED)
        super.onDestroyView()
    }

    /**
     * 当隐藏时
     *
     * 2023-07-03 01:29:16 周一 上午
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        mBaseEvent.setBoolean(HIDDEN_CHANED, hidden)
    }
}

/**
 * The failure text carried by a book intent, when the intent type has one.
 *
 * [BookIntent.GetComicChapter] and [BookIntent.GetNovelChapter] both expose
 * `invalidResp`; other intents do not, and return null here.
 */
private fun com.crow.module_book.model.intent.BookIntent.invalidRespOf(): String? = when (this) {
    is com.crow.module_book.model.intent.BookIntent.GetComicChapter -> invalidResp
    is com.crow.module_book.model.intent.BookIntent.GetNovelChapter -> invalidResp
    else -> null
}
