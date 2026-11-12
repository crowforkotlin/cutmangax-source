package com.crow.module_anime.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_anime.R
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.info.AnimeInfoResp
import com.crow.module_anime.ui.activity.AnimeActivity
import com.crow.module_anime.ui.compose.AnimeInfoScreen
import com.crow.module_anime.ui.compose.AnimeInfoUiState
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 番剧详情页宿主。
 *
 * 只做四件事：把两个 MVI 意图流翻译成 [AnimeInfoUiState]、把刷新与章节点击发回
 * ViewModel/导航、繁简转换、启动播放页；渲染全在 [AnimeInfoScreen]。
 *
 * 这里没有继承 BaseMviFragment：基类要求子类提供 ViewBinding，而本页根视图是
 * ComposeView。它的 onOutput 只是把意图流接到生命周期上，这里用同样的
 * [repeatOnLifecycle] + `mVM.output` 组合替代。
 */
class AnimeInfoFragment : Fragment() {

    private val mVM by viewModel<AnimeViewModel>()

    private var mState by mutableStateOf(AnimeInfoUiState())

    /**
     * 未改写的封面地址。
     *
     * 跳到图片页时由那边统一做代理改写与"原图"判断；如果这里先改写一次，
     * 图片页会再改写一次，代理地址就被拼了两次。
     */
    private var mRawCover: String? = null

    /** 路径参数缺失时接口必然 404，用空串走同一条失败分支即可，不需要额外兜底。 */
    private val mPathword: String by lazy { arguments?.getString(MangaXStrings.PATH_WORD).orEmpty() }

    private val mName: String by lazy { arguments?.getString(MangaXStrings.NAME).orEmpty() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    AnimeInfoScreen(
                        state = mState,
                        onBack = ::back,
                        onRefresh = ::refresh,
                        onCoverClick = ::openCover,
                        onChapterClick = ::playChapter,
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(view)

        // 标题先用导航参数顶上，详情回来后再换成接口里的名字（可能与列表页的简称不同）
        mState = mState.copy(name = mName)

        repeatOnLifecycle {
            mVM.output { intent ->
                when (intent) {
                    is AnimeIntent.PageInfoIntent -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                mState = mState.copy(isRefreshing = false, isLoadingInfo = false)
                                toast(getString(mangaR.string.mangax_loading_error))
                            }
                            .doOnSuccess {
                                val info = intent.info ?: return@doOnSuccess
                                loadInfoPage(info)
                                // 详情拿到后再请求章节：章节接口要的 pathword 与详情一致，
                                // 分开请求可以让详情先显示出来，不必等章节。
                                mVM.input(AnimeIntent.ChapterListIntent(intent.pathword))
                            }
                    }

                    is AnimeIntent.ChapterListIntent -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                mState = mState.copy(isRefreshing = false, isError = true)
                            }
                            .doOnSuccess {
                                val chapters = intent.chapters ?: return@doOnSuccess
                                mState = mState.copy(
                                    chapters = chapters.mList,
                                    isError = false,
                                    isRefreshing = false,
                                )
                            }
                    }

                    else -> {}
                }
            }
        }

        mVM.input(AnimeIntent.PageInfoIntent(mPathword))
    }

    private fun back() {
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    private fun refresh() {
        mState = mState.copy(isRefreshing = true, isError = false)
        mVM.input(AnimeIntent.PageInfoIntent(mPathword))
        mVM.input(AnimeIntent.ChapterListIntent(mPathword))
    }

    /**
     * 显示详情内容。
     *
     * 简繁转换是 native 调用，旧实现同样在协程里做：转换失败时
     * [MangaXChineseConverter.convert] 会退回原文，所以这里不需要 try/catch。
     */
    private fun loadInfoPage(info: AnimeInfoResp) {
        val anim = info.mCartoon
        mRawCover = anim.mCover
        mState = mState.copy(
            name = anim.mName.ifEmpty { mName },
            cover = getImageUrlByProxy(anim.mCover),
            company = getString(R.string.anime_company, anim.mCompany.mName),
            hot = getString(R.string.anime_hot, formatHotValue(anim.mPopular)),
            showTime = getString(R.string.anime_show_time, anim.mYears),
            updateTime = getString(R.string.anime_update_time, anim.mDatetimeUpdated.orEmpty()),
            newChapter = getString(R.string.anime_new_chapter, anim.mLastChapter.mName),
            brief = anim.mBrief.removeWhiteSpace(),
            themes = anim.mTheme.map { it.mName },
            isLoadingInfo = false,
        )

        if (!MangaXPreferencesConfig.mChineseConvert) return

        viewLifecycleOwner.lifecycleScope.launch {
            // 标签是一个一个转换的（每次转换都会走一遍 native），用循环而不是 map：
            // 挂起函数放进集合变换里容易读错，这里显式写清楚。
            val convertedThemes = ArrayList<String>(anim.mTheme.size)
            for (theme in anim.mTheme) {
                convertedThemes.add(MangaXChineseConverter.convert(theme.mName))
            }
            mState = mState.copy(
                name = MangaXChineseConverter.convert(anim.mName),
                brief = MangaXChineseConverter.convert(anim.mBrief.removeWhiteSpace()),
                newChapter = MangaXChineseConverter.convert(getString(R.string.anime_new_chapter, anim.mLastChapter.mName)),
                themes = convertedThemes,
            )
        }
    }

    /** 点封面看大图；没有封面时提示，与旧实现一致。 */
    private fun openCover() {
        val cover = mRawCover
        if (cover.isNullOrEmpty()) {
            toast(getString(mangaR.string.mangax_loading_error))
            return
        }
        findNavController().navigate(
            resId = mangaR.id.appImageFragment,
            args = bundleOf(
                MangaXStrings.IMAGE_URL to cover,
                MangaXStrings.NAME to mName,
            ),
            navOptions = buildDefaultNavOption(),
        )
    }

    /**
     * 播放某一章。
     *
     * 章节 UUID 列表整份传过去：播放页要支持上下集切换，只传当前章会让它无法翻页。
     */
    private fun playChapter(pos: Int) {
        val chapter = mState.chapters.getOrNull(pos) ?: return
        if (MangaXPreferencesConfig.mHotToken.isEmpty()) {
            toast(getString(R.string.anime_token_error))
            return
        }
        if (chapter.mLines.isEmpty()) {
            toast(getString(R.string.anime_play_no_line))
            return
        }
        requireContext().startActivity<AnimeActivity> {
            putExtra(MangaXStrings.NAME, chapter.mName)
            putExtra(MangaXStrings.PATH_WORD, mPathword)
            putExtra(AnimeActivity.ANIME_CHAPTER_UUIDS, toJson(mState.chapters.map { it.mUUID }))
            putExtra(AnimeActivity.ANIME_CHAPTER_UUID_POSITION, pos)
        }
    }
}
