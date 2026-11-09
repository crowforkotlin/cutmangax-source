@file:Suppress("FunctionName", "NonAsciiCharacters")

package com.crow.module_book.ui.fragment

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.os.bundleOf
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentBinding
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.OnTabSelectedListener
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_comic/src/main/kotlin/com/crow/module_comic
 * @Time: 2023/3/14 0:04
 * @Author: CrowForKotlin
 * @Description: ComicInfoFragment
 * @formatter:on
 **************************/

@SuppressLint("RestrictedApi")
abstract class BookInfoFragment : BaseMviFragment<BookFragmentBinding>() {

    companion object {
        const val LOGIN_CHAPTER_HAS_BEEN_SETED = "LOGIN_CHAPTER_HAS_BEEN_SETED"
        const val HIDDEN_CHANED = "HIDDEN_CHANGED"
    }

    /** AppProgressFactory 进度加载 */
    protected var mProgressFactory: MangaXProgressFactory? = null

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
    protected val mBaseEvent = BaseEvent.getSIngleInstance()

    /** 添加章节选择器 */
    protected fun addBookMoreSelector(groups: Map<String, Group>?) {
        if (groups == null) {
            mBinding.moreTabLayout.isGone = true
        } else {
            // 没有添加选项卡则执行内部逻辑
            if (!mIsMoreTabAlreadyAdded) {
                groups.entries.forEach { entry ->
                    val tab = mBinding.moreTabLayout.newTab()
                    tab.tag = entry.value.mPathWord
                    lifecycleScope.tryConvert(entry.value.mName, tab::setText)
                    mBinding.moreTabLayout.addTab(tab)
                }
                mIsMoreTabAlreadyAdded = true
                mBinding.moreTabLayout.animateFadeIn(BASE_ANIM_300L)
            }
        }
    }

    /** 添加章节选择器 */
    protected fun addBookChapterSlector(comicChapterResp: ComicChapterResp?, novelChapterResp: NovelChapterResp?, isChangeGroup: Boolean?) {

        if (isChangeGroup == true) {
            mIsTabAlreadyAdded = false
            mBinding.chapterTabLayout.removeAllTabs()
        }

        // 计算选项卡个数，使用向上取整的方式
        val tabItemCount = ((comicChapterResp?.mTotal?.plus(99) ?: novelChapterResp?.mTotal?.plus(99)) ?: return run {
            if (mBinding.chapterTabLayout.isVisible) {
                mBinding.chapterTabLayout.animateFadeOutGone()
            }
        }) / 100

        // 没有添加选项卡则执行内部逻辑
        if (!mIsTabAlreadyAdded) {

            // 选项卡个数 大于 1
            if (tabItemCount > 1) {

                // 循环选项卡个数
                repeat(tabItemCount) {

                    // 创建tab
                    val tab = mBinding.chapterTabLayout.newTab()

                    // 获取并设置text
                    tab.text = if (it == 0) "1-100" else "${it * 100 + 1}-${it * 100 + 100}"

                    // 添加Tab
                    mBinding.chapterTabLayout.addTab(tab)
                }

                // 章节选择器 淡入
                mBinding.chapterTabLayout.animateFadeIn(BASE_ANIM_300L)
            }
            else {
                if (mBinding.chapterTabLayout.isVisible) {
                    mBinding.chapterTabLayout.animateFadeOutGone()
                }
            }

            // 设置已经添加选项卡为true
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
                mBinding.moreTabLayout.isEnabled = true
                mBinding.chapterTabLayout.isEnabled = true
                if (mBinding.bookInfoRefresh.isRefreshing) mBinding.bookInfoRefresh.finishRefresh()
                if (mBinding.chapterList.adapter?.itemCount == 0) {
                    if (mBinding.baseChild.isVisible) mBinding.baseChild.animateFadeOutInVisibility()
                }
                if (mBinding.bookInfoRefresh.isRefreshing) processChapterErrorResult(intent.invalidRespOf())
                mBinding.bookInfoRefresh.finishRefresh()
                launchDelay(300L) {
                    processChapterErrorResult(intent.invalidRespOf())
                }
            }
            .doOnSuccess {
                mBinding.moreTabLayout.isEnabled = true
                mBinding.chapterTabLayout.isEnabled = true
                if (mBinding.bookInfoRefresh.isRefreshing) mBinding.bookInfoRefresh.finishRefresh()
                when(intent) {
                    is BookIntent.GetComicChapter -> showChapterPage(intent.comicChapter, intent.invalidResp, intent.isChangeGroup)
                    is BookIntent.GetNovelChapter -> showChapterPage(intent.novelChapter, intent.invalidResp, null)
                    else -> {}
                }
            }
    }

    /**
     * 处理章节错误响应
     */
    /**
     * Shows why the chapter list is empty.
     *
     * The placeholder used to be a fixed sentence, which hid the server's own
     * explanation: code 210 covers both throttling and "this work was delisted or
     * merged", and only the message tells them apart. When the caller knows the
     * reason it is appended, so the screen never shows a generic failure for a
     * condition the server already described.
     */
    private fun processChapterErrorResult(reason: String? = null) {
        if (!reason.isNullOrBlank()) {
            mBinding.comicInfoErrorTips.text = reason
        }
        if (!mBinding.comicInfoErrorTips.isVisible) {
            mBinding.comicInfoErrorTips.animateFadeIn()
            mBinding.chapterList.animateFadeOutInVisibility()
        } else mBinding.comicInfoErrorTips.animateFadeIn()
    }

    /**
     * 处理章节失败的结果
     * @param invalidResp 失败的结果
     */
    protected fun processChapterFailureResult(invalidResp: String?) {
        if (mBinding.bookInfoRefresh.isRefreshing) mBinding.root.showSnackBar(invalidResp ?: getString(mangaR.string.mangax_unknow_error))
        else {
            mBinding.bookInfoRefresh.finishRefresh()
            mBinding.comicInfoErrorTips.animateFadeIn()
            mBinding.root.showSnackBar(invalidResp ?: getString(mangaR.string.mangax_unknow_error))
        }
    }

    /**
     * 设置AddToBookshelf按钮
     */
    protected fun setButtonAddToBookshelf() {
        mBinding.bookInfoAddToBookshelf.tag = null
        mBinding.bookInfoAddToBookshelf.setIconResource(R.drawable.book_ic_love_24dp)
    }

    /**
     * 设置RemoveFromBookshelf按钮
     */
    protected fun setButtonRemoveFromBookshelf() {
        mBinding.bookInfoAddToBookshelf.tag = Unit
        mBinding.bookInfoAddToBookshelf.setIconResource(R.drawable.book_ic_love_red_24dp)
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

    /** 获取ViewBinding */
    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentBinding.inflate(inflater)

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top)
            mBinding.chapterList.updatePadding(bottom = insets.bottom)
//            mBinding.bottomAppbar.updatePadding(bottom = insets.bottom)
        }

        // 设置 漫画图的卡片 宽高
        mBinding.bookInfoCardview.layoutParams.height = appComicCardHeight
        mBinding.bookInfoCardview.layoutParams.width = appComicCardWidth

        // 设置刷新时不允许列表滚动
        mBinding.bookInfoRefresh.setDisableContentWhenRefresh(true)

        val more = ". . ."
        mBinding.desc.text = more
        mBinding.name.text = mName
        mBinding.status.text = getString(R.string.BookComicStatus, more)
        mBinding.author.text = getString(R.string.book_author, more)
        mBinding.hot.text = getString(R.string.book_hot, more)
        mBinding.update.text = getString(R.string.book_update, more)
        mBinding.chapter.text = getString(R.string.book_new_chapter, more)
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

        // 返回事件
        mBinding.bookInfoBack.setClickListener { navigateBack() }

        mBinding.moreTabLayout.addOnTabSelectedListener(object : OnTabSelectedListener {
            override fun onTabUnselected(p0: TabLayout.Tab) { }
            override fun onTabReselected(tab: TabLayout.Tab) { }
            override fun onTabSelected(tab: TabLayout.Tab) {
                mBaseEvent.interval {
                    // 当选项卡添加完成后就会触发该逻辑
                    if (!mIsMoreTabAlreadyAdded) return@interval
                    mBinding.moreTabLayout.isEnabled = false
                    mBinding.bookInfoRefresh.autoRefreshAnimationOnly()
                    mVm.reCountPos(tab.position)
                    mVm.input(BookIntent.GetComicChapter(mPathword, tab.tag.toString(), 0, true))
                }
            }
        })

        // 章节选择器 Tab 点击事件 0-100话 101-200话
        mBinding.chapterTabLayout.addOnTabSelectedListener(object : OnTabSelectedListener {
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
            override fun onTabSelected(tab: TabLayout.Tab) {
                mBaseEvent.interval {
                    // 当选项卡添加完成后就会触发该逻辑
                    if (!mIsTabAlreadyAdded) return@interval
                    mBinding.chapterTabLayout.isEnabled = false
                    mBinding.bookInfoRefresh.autoRefreshAnimationOnly()
                    mVm.reCountPos(tab.position)
                    mVm.input(BookIntent.GetComicChapter(mPathword))
                }
            }
        })

        // 刷新
        mBinding.bookInfoRefresh.setOnRefreshListener { mBaseEvent.interval { onRefresh() } ?: mBinding.bookInfoRefresh.finishRefresh() }
    }

    /** Lifecycle onDestoryView */
    override fun onDestroyView() {
        mCommentFragment = null
        // 设置成false是因为 当View重新创建的时候 可以重新添加章节选择器
        mIsTabAlreadyAdded = false
        mIsMoreTabAlreadyAdded = false
        mProgressFactory?.remove()?.removeProgressListener()
        mProgressFactory = null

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
