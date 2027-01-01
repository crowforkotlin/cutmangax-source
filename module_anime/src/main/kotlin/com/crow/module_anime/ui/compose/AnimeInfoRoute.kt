package com.crow.module_anime.ui.compose

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.crow.base.tools.extensions.removeWhiteSpace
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
import com.crow.mangax.ui.compose.ProvideDetailTextScale
import com.crow.module_anime.R
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.info.AnimeInfoResp
import com.crow.module_anime.ui.activity.AnimeActivity
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import com.crow.mangax.R as mangaR

/**
 * 番剧详情页的路由前缀。拼真值导航用 [BASE]，建图用 [PATTERN]。
 *
 * 与漫画详情（`detail/comic`）分开：两者渲染的 Route、请求流与播放方式都不同，
 * 混在同一个目的地里只能在内部再分叉，还容易再次点错页。
 */
const val BASE = "anime/detail"

/** 建图用 pattern：必须保留 `{pathword}` / `{name}` 两个占位段，否则 composable() 建图即崩。 */
const val PATTERN = "anime/detail/{pathword}/{name}"

/** 路由实参名，与 [MangaXStrings] 的键一致，AppRoot 建图时用它声明 navArgument。 */
const val ARG_PATHWORD = "pathword"
const val ARG_NAME = "name"

/**
 * 拼出番剧详情页的去向。
 *
 * 两段都编码：名字里可能带 `/`、`?` 与中文，路径词虽然目前都是 slug，
 * 但一旦哪天带上特殊字符，未编码会让占位段错位到别的目的地。
 */
fun build(
    pathword: String,
    name: String,
): String = "$BASE/${Uri.encode(pathword)}/${Uri.encode(name)}"

/**
 * 番剧详情页目的地。
 *
 * 对应原来的 [com.crow.module_anime.ui.fragment.AnimeInfoFragment]：把两个 MVI 意图流翻译成
 * [AnimeInfoUiState]、把刷新与章节点击发回 ViewModel、繁简转换、启动播放页，渲染全在 [AnimeInfoScreen]。
 *
 * 与 Fragment 版的差别只有宿主形态：
 * - 生命周期作用域由 [LaunchedEffect] / [rememberCoroutineScope] 承担，原来靠 repeatOnLifecycle；
 * - 返回与封面预览靠回调上抛，本页不持有 NavController；
 * - 系统栏内边距由外壳的 Scaffold 统一加过，不再自己调 immersionPadding；
 * - 播放仍是独立的 [AnimeActivity]（播放器不在 Compose 里，也不该在），本页只负责发 Intent。
 *
 * @param pathword 番剧路径词，缺失时接口必然 404，交给同一条失败分支即可。
 * @param name 列表页的简称，详情回包到达前先顶上顶栏标题。
 * @param onBack 返回列表。
 * @param onCoverPreview 进入封面大图预览，参数是原始封面地址与番名。
 */
@Composable
fun AnimeInfoRoute(
    pathword: String,
    name: String,
    onBack: () -> Unit,
    /** 点题材标签：外壳负责跳到番剧分类结果页 */
    onTagClick: (themeName: String, pathWord: String) -> Unit = { _, _ -> },
    onCoverPreview: (imageUrl: String, name: String) -> Unit,
) {
    val context = LocalContext.current
    val vm: AnimeViewModel = koinViewModel()
    val scope = rememberCoroutineScope()

    // 标题先用导航参数顶上，详情回来后再换成接口里的名字（可能与列表页的简称不同）
    var state by remember(pathword, vm.currentHotHost, MangaXPreferencesConfig.mHotToken) { mutableStateOf(AnimeInfoUiState(name = name)) }

    /**
     * 未改写的封面地址。
     *
     * 跳到图片页时由那边统一做代理改写与"原图"判断；如果这里先改写一次，
     * 图片页会再改写一次，代理地址就被拼了两次。
     */
    var rawCover by remember(pathword, vm.currentHotHost, MangaXPreferencesConfig.mHotToken) { mutableStateOf<String?>(null) }

    /**
     * 显示详情内容。
     *
     * 简繁转换是 native 调用，旧实现同样在协程里做：转换失败时
     * [MangaXChineseConverter.convert] 会退回原文，所以这里不需要 try/catch。
     */
    fun loadInfoPage(info: AnimeInfoResp) {
        val anim = info.mCartoon
        rawCover = anim.mCover
        state =
            state.copy(
                name = anim.mName.ifEmpty { name },
                cover = getImageUrlByProxy(anim.mCover),
                company = context.getString(R.string.anime_company, anim.mCompany.mName),
                hot = context.getString(R.string.anime_hot, formatHotValue(anim.mPopular)),
                showTime = context.getString(R.string.anime_show_time, anim.mYears),
                updateTime = context.getString(R.string.anime_update_time, anim.mDatetimeUpdated.orEmpty()),
                newChapter = context.getString(R.string.anime_new_chapter, anim.mLastChapter.mName),
                brief = anim.mBrief.removeWhiteSpace(),
                themes = anim.mTheme.map { it.mName },
                isLoadingInfo = false,
            )

        if (!MangaXPreferencesConfig.mChineseConvert) return

        val token = MangaXPreferencesConfig.mHotToken
        val host = vm.currentHotHost
        scope.launch {
            // 标签是一个一个转换的（每次转换都会走一遍 native），用循环而不是 map：
            // 挂起函数放进集合变换里容易读错，这里显式写清楚。
            val convertedThemes = ArrayList<String>(anim.mTheme.size)
            for (theme in anim.mTheme) {
                convertedThemes.add(MangaXChineseConverter.convert(theme.mName))
            }
            val convertedName = MangaXChineseConverter.convert(anim.mName)
            val convertedBrief = MangaXChineseConverter.convert(anim.mBrief.removeWhiteSpace())
            val convertedChapter = MangaXChineseConverter.convert(context.getString(R.string.anime_new_chapter, anim.mLastChapter.mName))
            if (!vm.hasInfoFor(pathword) || vm.mInfoPage !== info || token != MangaXPreferencesConfig.mHotToken ||
                host != vm.currentHotHost
            ) {
                return@launch
            }
            state =
                state.copy(
                    name = convertedName,
                    brief = convertedBrief,
                    newChapter = convertedChapter,
                    themes = convertedThemes,
                )
        }
    }

    /** 详情成功后链发章节请求，避免重复刷新章节。 */
    fun refresh() {
        // 详情或章节请求尚未结束时忽略连续下拉，防止重复请求并保留旧内容
        if (state.isRefreshing || state.isLoadingInfo) return
        state = state.copy(isRefreshing = true, isError = false)
        vm.input(AnimeIntent.PageInfoIntent(pathword))
    }

    /** 点封面看大图；没有封面时提示，与旧实现一致 */
    fun openCover() {
        val cover = rawCover
        if (cover.isNullOrEmpty()) {
            toast(context.getString(mangaR.string.mangax_loading_error))
            return
        }
        onCoverPreview(cover, name)
    }

    /**
     * 播放某一章。
     *
     * 章节 UUID 列表整份传过去：播放页要支持上下集切换，只传当前章会让它无法翻页。
     */
    fun playChapter(pos: Int) {
        val chapter = state.chapters.getOrNull(pos) ?: return
        if (MangaXPreferencesConfig.mHotToken.isEmpty()) {
            toast(context.getString(R.string.anime_token_error))
            return
        }
        if (chapter.mLines.isEmpty()) {
            toast(context.getString(R.string.anime_play_no_line))
            return
        }
        context.startActivity<AnimeActivity> {
            putExtra(MangaXStrings.NAME, chapter.mName)
            putExtra(MangaXStrings.PATH_WORD, pathword)
            putExtra(AnimeActivity.ANIME_CHAPTER_UUIDS, toJson(state.chapters.map { it.mUUID }))
            putExtra(AnimeActivity.ANIME_CHAPTER_UUID_POSITION, pos)
        }
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVM.output，协程随组合树起落。
    // 必须放在下面的首屏请求之前，否则首屏那次请求的回包没人接。
    LaunchedEffect(vm, pathword, vm.currentHotHost, MangaXPreferencesConfig.mHotToken) {
        vm.output { intent ->
            when (intent) {
                is AnimeIntent.PageInfoIntent -> {
                    if (intent.pathword != pathword || !vm.isCurrentInfo(pathword, intent.requestId)) return@output
                    intent.mViewState
                        .doOnError { _, _ ->
                            state = state.copy(isRefreshing = false, isLoadingInfo = false, isError = true)
                            toast(context.getString(mangaR.string.mangax_loading_error))
                        }.doOnSuccess {
                            val info = intent.info
                            // 成功回包缺少详情时按失败处理，避免刷新态无法结束
                            if (info == null) {
                                state = state.copy(isRefreshing = false, isLoadingInfo = false, isError = true)
                                toast(context.getString(mangaR.string.mangax_loading_error))
                                return@doOnSuccess
                            }
                            loadInfoPage(info)
                            // 详情拿到后再请求章节：章节接口要的 pathword 与详情一致，
                            // 分开请求可以让详情先显示出来，不必等章节。
                            // 章节回包前保持刷新态，覆盖首次加载到章节回复间的防重入
                            state = state.copy(isRefreshing = true, isError = false)
                            vm.input(AnimeIntent.ChapterListIntent(intent.pathword))
                        }
                }

                is AnimeIntent.ChapterListIntent -> {
                    if (intent.pathword != pathword || !vm.isCurrentChapters(pathword, intent.requestId)) return@output
                    intent.mViewState
                        .doOnError { _, _ ->
                            state = state.copy(isRefreshing = false, isError = true)
                        }.doOnSuccess {
                            val chapters = intent.chapters
                            // 成功回包缺少章节时按失败处理，保留旧剧集并允许重试
                            if (chapters == null) {
                                state = state.copy(isRefreshing = false, isError = true)
                                return@doOnSuccess
                            }
                            state =
                                state.copy(
                                    chapters = chapters.mList,
                                    isError = false,
                                    isRefreshing = false,
                                )
                        }
                }

                else -> Unit
            }
        }
    }

    // 首屏：路径词变了才重拉，回到本页时不会平白多一次请求。
    // VM 里已经缓存了同一条番剧的详情与章节：从分类页返回时直接用缓存铺满页面，
    // 不再重发请求，否则会先闪一下加载态、再重建整页内容
    LaunchedEffect(pathword, vm.currentHotHost, MangaXPreferencesConfig.mHotToken) {
        val cachedInfo = vm.mInfoPage
        if (vm.hasInfoFor(pathword) && cachedInfo != null) {
            loadInfoPage(cachedInfo)
            if (!vm.chaptersLoaded) vm.input(AnimeIntent.ChapterListIntent(pathword))
            state =
                state.copy(
                    chapters = vm.mChaptersCache,
                    isLoadingInfo = false,
                    isRefreshing = !vm.chaptersLoaded,
                    isError = false,
                )
        } else {
            // 首屏请求期间显式保持加载态，避免下拉刷新重入
            state = state.copy(isLoadingInfo = true, isRefreshing = false, isError = false)
            vm.input(AnimeIntent.PageInfoIntent(pathword))
        }
    }

    ProvideDetailTextScale {
        AnimeInfoScreen(
            state = state,
            onBack = onBack,
            onRefresh = { refresh() },
            onCoverClick = { openCover() },
            onChapterClick = { playChapter(it) },
            onThemeClick = { name -> onTagClick(name, vm.mAnimeThemePaths[name].orEmpty()) },
            // 本页在 NavHost 里：系统栏内边距由 AppRoot 的 Scaffold 统一加过，
            // 顶栏与内容再各加一次会白多一整条状态栏 / 导航栏高度
            topBarWindowInsets = WindowInsets(0, 0, 0, 0),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        )
    }
}
