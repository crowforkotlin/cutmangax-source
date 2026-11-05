package com.crow.module_bookshelf.ui.fragment

import android.graphics.Typeface
import android.os.Bundle
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import androidx.activity.addCallback
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.os.bundleOf
import androidx.core.text.buildSpannedString
import androidx.core.view.children
import androidx.core.view.forEach
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.paging.PagingData
import androidx.recyclerview.widget.GridLayoutManager
import com.crow.base.tools.extensions.BASE_ANIM_100L
import com.crow.base.tools.extensions.BASE_ANIM_200L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_bookshelf.R
import com.crow.module_bookshelf.databinding.BookshelfFragmentBinding
import com.crow.module_bookshelf.model.intent.BookshelfIntent
import com.crow.module_bookshelf.ui.adapter.BookshelfRvAdapter
import com.crow.module_bookshelf.ui.view.BookshelfViewStub
import com.crow.module_bookshelf.ui.view.bookshelfViewStub
import com.crow.module_bookshelf.ui.viewmodel.BookshelfViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.navigation.koinNavGraphViewModel
import kotlin.properties.Delegates
import kotlin.system.exitProcess
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @RelativePath: com\crow\module_bookshelf\ui\fragment\BookShelfFragment.kt
 * @Path: D:\Programing\Android\2023\CopyManga\module_bookshelf\src\main\kotlin\com\crow\module_bookshelf\ui\fragment\BookShelfFragment.kt
 * @Author: CrowForKotlin
 * @Time: 2023/3/22 23:56 Wed PM
 * @Description: BookShelfFragment 因为书架模块的 轻小说和漫画的功能基本一致，所以两个Rv集成到一个Fragment下即可
 * @formatter:on
 *************************/
open class BookshelfFragment : BaseMviFragment<BookshelfFragmentBinding>() {

    /**
     * 书架VM
     *
     * 2023-07-01 20:26:12 周六 下午
     */
    private val mVm by koinNavGraphViewModel<BookshelfViewModel>(mangaR.id.app_main_fragment_nav)
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    /**
     * Bookshelf Comic适配器
     *
     * 2023-07-07 21:49:53 周五 下午
     */
    private var mComicAdapter: BookshelfRvAdapter? = null
    private var mNovelAdapter: BookshelfRvAdapter? = null

    /**
     * 前缀和后缀
     *
     * 2023-10-29 21:00:35 周日 下午
     * @author crowforkotlin
     */
    private var  mSubtitle: String by Delegates.observable("0") { _, _, new ->
        mBinding.topbar.subtitle = buildSpannedString { append("$new / 999", StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }


    /**
     * ViewStub
     *
     * 2023-10-30 23:21:20 周一 下午
     * @author crowforkotlin
     */
    private var mViewStub: BookshelfViewStub? = null

    /**
     * 刷新任务
     *
     * 2023-10-31 01:04:17 周二 上午
     * @author crowforkotlin
     */
    private var mRefreshJob: Job? = null

    /**
     * 获取ViewBinding
     *
     * 2023-07-07 21:55:05 周五 下午
     */
    override fun getViewBinding(inflater: LayoutInflater) =
        BookshelfFragmentBinding.inflate(inflater)

    /**
     * Lifecycle onDestroyView
     *
     * 2023-07-07 21:52:59 周五 下午
     */
    override fun onDestroyView() {
        super.onDestroyView()
        mViewStub = null
        mComicAdapter = null
        mRefreshJob?.cancel()
        mRefreshJob = null
    }

    /**
     * 初始化视图
     *
     * 2023-07-07 21:54:34 周五 下午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // refresh config
        mBinding.refresh.setDisableContentWhenRefresh(true)

        // 设置加载动画独占1行，卡片3行
        (mBinding.comicList.layoutManager as GridLayoutManager)
            .spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) : Int {
                return if (position == mComicAdapter?.itemCount && (mComicAdapter ?: return 1).itemCount > 0) 3 else 1
            }
        }

        // add recyclerview footer
        mBinding.comicList.adapter = BookshelfRvAdapter(viewLifecycleOwner.lifecycleScope) {
            requireActivity().navigate(resId = mangaR.id.appComicInfoFragment, args = bundleOf(MangaXStrings.PATH_WORD  to it.mPathword, MangaXStrings.NAME to it.mName))
        }
            .apply { mComicAdapter = this }
            .withLoadStateFooter(MangaXLoadStateAdapter { mComicAdapter?.retry() })

        // add recyclerview footer
        mBinding.novelList.adapter = BookshelfRvAdapter(viewLifecycleOwner.lifecycleScope) {
            requireActivity().navigate(resId = mangaR.id.appNovelInfoFragment, args = bundleOf(MangaXStrings.PATH_WORD  to it.mPathword, MangaXStrings.NAME to it.mName))
        }
            .apply { mNovelAdapter = this }
            .withLoadStateFooter(MangaXLoadStateAdapter { mComicAdapter?.retry() })
    }
    override fun onStart() {
        super.onStart()
        mBackDispatcher = requireActivity().onBackPressedDispatcher.addCallback(this) {
            appEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) { toast(getString(
                    com.crow.base.R.string.base_exit_app)) }
                override fun onIntervalFailure(gapTime: Long) {
                    requireActivity().finish()
                    exitProcess(0)
                }
            })
        }
    }
    /**
     * 初始化事件
     *
     * 2023-07-07 21:54:43 周五 下午
     */
    override fun initListener() {

        mBinding.comicList.setOnScrollChangeListener { _, _, _, _, _ ->
            if (mBinding.topbar.isOverflowMenuShowing) { mBinding.comicList.stopScroll() }
        }

        // 刷新监听
        mBinding.refresh.setOnRefreshListener { refresh ->

            // 尚未登录
            if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
                toast(getString(R.string.bookshelf_identity_expired))
                refresh.finishRefresh()
                return@setOnRefreshListener
            }

            mRefreshJob = viewLifecycleScope {
                // 刷新超时取消
                delay(BaseEvent.BASE_FLAG_TIME_1000 shl 2)
                refresh.finishRefresh()
            }

            if (isComicMode()) {
                mComicAdapter?.refresh()
            } else {
                mNovelAdapter?.refresh()
            }
        }

        // Toolbar Menu
        mBinding.topbar.setOnMenuItemClickListener { menuItem ->
            BaseEvent.getSIngleInstance().interval {
                mVm.sendGetBookshelfInent(
                    when(menuItem.itemId) {
                        R.id.bookshelf_menu_sort_add -> "-datetime_modifier"
                        R.id.bookshelf_menu_sort_update -> "-datetime_updated"
                        R.id.bookshelf_menu_sort_readed -> "-datetime_browse"
                        else -> {
                            setCurrentMode(isComic = !isComicMode())
                            if (isComicMode()) {
                                mBinding.comicList.animateFadeIn()
                                mBinding.novelList.animateFadeOutGone()
                            } else {
                                mBinding.novelList.animateFadeIn()
                                mBinding.comicList.animateFadeOutGone()
                            }
                            return@interval
                        }
                    }
                )
                viewLifecycleScope(initializeDelay = BASE_ANIM_100L) {
                    mComicAdapter?.submitData(PagingData.empty())
                    toCollectBookshelfState()
                }
            }
            true
        }
    }

    /**
     * 初始化观察者
     *
     * 2023-07-07 21:53:56 周五 下午
     */
    override fun initObserver(saveInstanceState: Bundle?) {


        viewLifecycleScope {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP && event.second is Int && event.second == mangaR.id.main_menu_bookshelf) {
                    fragmentScope {
                        if (isComicMode()) {
                            mBinding.comicList.tryScrollToPosition()
                        } else {
                            mBinding.novelList.tryScrollToPosition()
                        }
                    }
                }
            }
        }

        // 接收意图
        mVm.onOutput { intent ->
            when (intent) {
                is BookshelfIntent.GetComic -> {
                    onMode(isComic = true,
                        onNovel = {},
                        onComic = {
                            intent.mViewState
                                .doOnSuccess {
                                    onLoadDataSuccess()
                                    onLoadDataResult(intent.bookshelfComicResp?.mTotal ?: 0)
                                }
                                .doOnError { code, msg ->
                                    onLoadDataSuccess()
                                    intent.withState {
                                        onLoadDataError(code, msg, mComicAdapter?.itemCount ?: 0)
                                    }
                                }
                        }
                    )
                }
                is BookshelfIntent.GetNovel -> {
                    onMode(
                        isComic = false,
                        onComic = { },
                        onNovel = {
                            intent.mViewState
                                .doOnError { code, msg ->
                                    onLoadDataSuccess()
                                    intent.withState {
                                        onLoadDataError(code, msg, mNovelAdapter?.itemCount ?: 0)
                                    }
                                }
                                .doOnSuccess {
                                    onLoadDataSuccess()
                                    onLoadDataResult(intent.bookshelfNovelResp?.mTotal ?: 0)
                                }
                        }
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mViewStub = bookshelfViewStub(mBinding.tips, viewLifecycleOwner.lifecycle) { }
        if (isComicMode()) {
            mBinding.novelList.isGone = true
            mBinding.topbar.menu.getItem(0).title = getString(R.string.bookshelf_novel_bold)
            mBinding.topbar.title = "${getString(R.string.bookshelf_name)}x${getString(R.string.bookshelf_comic)}"
            mSubtitle = mVm.mComicTotal.toString()
        } else {
            mBinding.comicList.isGone = true
            mBinding.topbar.menu.getItem(0).title = getString(R.string.bookshelf_comic_bold)
            mBinding.topbar.title = "${getString(R.string.bookshelf_name)}x${getString(R.string.bookshelf_novel)}"
            mSubtitle = mVm.mNovelTotal.toString()
        }
        toCollectBookshelfState()
        super.onViewCreated(view, savedInstanceState)
    }

    private fun isComicMode() : Boolean { return arguments?.getBoolean("currentIsComic", true) ?: true }
    private fun setCurrentMode(isComic: Boolean) {
        setValue("currentIsComic", isComic)
        if (isComic) {
            mBinding.topbar.menu.getItem(0).title = getString(R.string.bookshelf_novel_bold)
            mBinding.topbar.title = "${getString(R.string.bookshelf_name)}x${getString(R.string.bookshelf_comic)}"
            mSubtitle = "${mVm.mComicTotal}"
            if (mComicAdapter?.itemCount == 0) {
                if (mBinding.comicList.isVisible) mBinding.comicList.isVisible = false
                if (mViewStub?.isGone() == true) mViewStub?.loadLayout(visible = true, animation = true)
            } else {
                if (mViewStub?.isVisible() == true) mViewStub?.loadLayout(visible = false, animation = true)
            }
        } else {
            mBinding.topbar.menu.getItem(0).title = getString(R.string.bookshelf_comic_bold)
            mBinding.topbar.title = "${getString(R.string.bookshelf_name)}x${getString(R.string.bookshelf_novel)}"
            mSubtitle = "${mVm.mNovelTotal}"
            if (mNovelAdapter?.itemCount == 0) {
                if (mBinding.novelList.isVisible) mBinding.novelList.isVisible = false
                if (mViewStub?.isGone() == true) mViewStub?.loadLayout(visible = true, animation = true)
            } else {
                if (mViewStub?.isVisible() == true) mViewStub?.loadLayout(visible = false, animation = true)
            }
        }
        mBinding.topbar.forEach {
            if (it is AppCompatTextView) {
                it.animateFadeIn().setDuration(BASE_ANIM_200L shl 1)
            }
        }
    }
    private fun setValue(key: String, value: Any) {
        if (arguments == null) { arguments = Bundle() }
        when(value) {
            is Int -> {
                arguments?.putInt(key, value)
            }
            is Boolean -> {
                arguments?.putBoolean(key, value)
            }
            is Float -> {
                arguments?.putFloat(key, value)
            }
        }
    }

    /**
     * Mvi Intent Output
     *
     * 2023-07-07 21:55:12 周五 下午
     */
    private fun toCollectBookshelfState() {
        val isComicFlowPageEmpty = mVm.mComicFlowPager == null
        val isNovelFlowPageEmpty = mVm.mNovelFlowPager == null
        if (isComicFlowPageEmpty || mVm.mComicTotal == 0) {
            mVm.input(BookshelfIntent.GetComic())
        }
        if (isNovelFlowPageEmpty || mVm.mNovelTotal == 0) {
            mVm.input(BookshelfIntent.GetNovel())
        }
        if (isComicFlowPageEmpty || isNovelFlowPageEmpty) {
            mBinding.refresh.autoRefreshAnimationOnly()
        }

        mVm.mComicFlowPager?.onCollect(this) { data ->
            mComicAdapter?.submitData(data)
        }
        mVm.mNovelFlowPager?.onCollect(this) { data ->
            mNovelAdapter?.submitData(data)
        }
    }
    private fun onLoadDataSuccess() {
        mBinding.refresh.finishRefresh()
        mRefreshJob?.cancel()
    }
    private inline fun onMode(isComic: Boolean, onComic: () -> Unit, onNovel: () -> Unit) {
        if (isComic) {
            if (isComicMode()) {
                onComic()
            }
        } else {
            if (!isComicMode()) {
                onNovel()
            }
        }
    }
    private fun onLoadDataError(code: Int, msg: String?, itemCount: Int) {

        // On a fresh install no account has been signed in, so the collect list comes
        // back 401 and the bookshelf would otherwise sit on its loading animation with
        // no explanation. This check runs before the generic error view so the reason
        // is stated instead of a retry prompt.
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            if (itemCount == 0) {
                if (mBinding.comicList.isVisible) { mBinding.comicList.animateFadeOutGone() }
                if (mBinding.novelList.isVisible) { mBinding.novelList.animateFadeOutGone() }
                fragmentResumeScope {
                    if (mComicAdapter?.itemCount == 0 && mNovelAdapter?.itemCount == 0) {
                        if (mViewStub?.isGone() == true) {
                            mViewStub?.loadLayout(visible = true, animation = true)
                        }
                    }
                }
            }
            mBinding.root.showSnackBar(getString(R.string.bookshelf_identity_expired))
            return
        }

        // 适配器数据为0 则处理错误->隐藏视图
        if (itemCount == 0) {
            if (mBinding.comicList.isVisible) { mBinding.comicList.animateFadeOutGone() }
            if (mBinding.novelList.isVisible) { mBinding.novelList.animateFadeOutGone() }
            mViewStub!!.loadLayout(visible = true, animation = true)
        }

//        "BOOKSHELF ERROR : $msg \t TOKEN : ${MangaXPreferencesConfig.mCopyToken}".log()

             // 处理Token错误
        // The repository always sends an `authorization: Token` header, so the server
        // answers "Invalid token header. No credentials provided." and clears the
        // cookie. Reporting that text would be misleading: nobody tried to sign in.
        // Both the signed-out refresh path and the bookshelf's own error path land
        // here, and the snackbar is safe to show from either.
        fragmentResumeScope {
            if (mComicAdapter?.itemCount == 0 && mNovelAdapter?.itemCount == 0) {
                if (mViewStub?.isGone() == true) {
                    mViewStub?.loadLayout(visible = true, animation = true)
                }
            }
            mBinding.root.showSnackBar(getString(R.string.bookshelf_identity_expired))
        }
        return

        // 处理Token错误校验
        mBinding.root.processTokenError(code, msg,
            onCancel = {
                mComicAdapter?.retry()
                mMangaXVm.asyncClearAccountCacheData()
            },
            onConfirm = {
                mMangaXVm.asyncClearAccountCacheData()
                requireActivity().navigate(resId = mangaR.id.appMineLoginFragment)
            }
        )
    }
    private fun onLoadDataResult(totalCount: Int) {
        if (isComicMode()) {
            if (!mBinding.comicList.isVisible) { mBinding.comicList.animateFadeIn() }
            val total = mVm.mComicTotal.toString()
            if (mSubtitle != total) {
                mBinding.topbar.children.findLast { it is AppCompatTextView }?.animateFadeIn()
            }
            mSubtitle = total
            if (totalCount == 0 && mComicAdapter?.itemCount == 0) {
                if (mBinding.comicList.isVisible) mBinding.comicList.isVisible = false
                if (mViewStub?.isGone() == true) mViewStub?.loadLayout(visible = true, animation = true)
            } else {
                if (mViewStub?.isVisible() == true) {
                    mViewStub?.loadLayout(visible = false, animation = true)
                }
            }
        } else {
            if (!mBinding.novelList.isVisible) { mBinding.novelList.animateFadeIn() }
            val total = mVm.mNovelTotal.toString()
            if (mSubtitle != total) {
                mBinding.topbar.children.findLast { it is AppCompatTextView }?.animateFadeIn()
            }
            mSubtitle = total
            if (totalCount == 0 && mNovelAdapter?.itemCount == 0) {
                if (mBinding.novelList.isVisible) mBinding.novelList.isVisible = false
                if (mViewStub?.isGone() == true) mViewStub?.loadLayout(visible = true, animation = true)
            } else {
                if (mViewStub?.isVisible() == true) {
                    mViewStub?.loadLayout(visible = false, animation = true)
                }
            }
        }
    }
}