package com.crow.module_book.ui.fragment.comic

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.network.BookRepository
import com.crow.module_book.ui.compose.DownloadManagerScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.android.ext.android.get
import com.crow.base.R as baseR
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import com.crow.module_book.ui.compose.DownloadCard
import com.crow.module_book.ui.compose.DownloadCardUiState
import android.view.ViewGroup

/**
 * 下载管理：磁盘上已经存了什么。
 *
 * 版式与书架一致：顶部两个 Tab 切换类型，下方 3 列网格卡片。
 * - 漫画：一部作品一张卡片，使用已缓存的作品封面；
 * - 小说：一卷一张卡片，显示作品封面、作品名和卷名。
 *
 * 目录扫描与删除在 IO 线程执行，界面仅提交结果给适配器。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView。
 * 顶栏、分栏与空状态由 [DownloadManagerScreen] 绘制，卡片网格也已经是 Compose：
 * LazyVerticalGrid 直接渲染本地读取到的行数据。
 */
class DownloadManagerFragment : Fragment() {

    private var mRefreshJob: Job? = null
    private val mDeletingKeys = mutableSetOf<String>()

    /** 当前分栏；与分栏 Tab 的 position 对应。 */
    private var mTab by mutableStateOf(Tab.COMIC)

    private var mIsEmpty by mutableStateOf(false)

    /**
     * 卡片适配器。
     *
     * 不放在 AndroidView 的 factory 里建：目录扫描可能在第一次布局之前就返回，
     * 那时还没有 RecyclerView 可以挂载；ListAdapter 会先存着列表，挂载后自己显示。
     */
    /** 当前分栏的行数据，由 Compose 直接渲染 */
    private var mRows by mutableStateOf<List<Row>>(emptyList())

    private enum class Tab { COMIC, NOVEL }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    DownloadManagerScreen(
                        tab = if (mTab == Tab.COMIC) 0 else 1,
                        isEmpty = mIsEmpty,
                        onBack = { back() },
                        onTabChange = { selectTab(it) },
                        list = { DownloadGrid() },
                    )
                }
            }
        }
    }

    /** 卡片网格：列数由 [MangaXGrid.resolveColumns] 按窗口宽度决定。 */
    @Composable
    private fun DownloadGrid() {
        val columns = MangaXGrid.resolveColumns(LocalContext.current)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
        ) {
            items(mRows, key = { it.mKey }) { row ->
                DownloadCard(
                    state = DownloadCardUiState(
                        title = row.mTitle,
                        subtitle = row.mSubtitle,
                        cover = row.mCover,
                    ),
                    onClick = { openDetail(row) },
                    onLongClick = { delete(row) },
                )
            }
        }
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 整页让出状态栏与导航栏：顶栏与网格都不该被系统栏盖住
        immersionPadding(view)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroyView() {
        mRefreshJob?.cancel()
        mRefreshJob = null
        super.onDestroyView()
    }

    private fun back() {
        navigateBack()
    }

    private fun selectTab(position: Int) {
        val tab = if (position == 0) Tab.COMIC else Tab.NOVEL
        if (tab == mTab) return
        mTab = tab
        refresh()
    }

    /** 新刷新取消旧任务，避免快速切换分栏后显示上一个分栏的数据。 */
    private fun refresh() {
        val context = requireContext().applicationContext
        val tab = mTab
        mRefreshJob?.cancel()
        mRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
            val rows = withContext(Dispatchers.IO) {
                when (tab) {
                    Tab.COMIC -> comicRows(context)
                    Tab.NOVEL -> novelRows(context)
                }
            }
            mIsEmpty = rows.isEmpty()
            mRows = rows
            if (tab == Tab.NOVEL) {
                // 先显示本地条目，再按作品补齐旧下载；失败保留本地结果。
                val missing = withContext(Dispatchers.IO) {
                    NovelDownloadStore.listVolumes(context)
                        .filter { it.mBookName.isNullOrBlank() || it.mCover.isNullOrBlank() }
                        .map { it.mPathword }.distinct()
                }
                val repository = if (missing.isNotEmpty()) get<BookRepository>() else null
                for (pathword in missing) {
                    try {
                        val response = withTimeout(12_000L) { repository!!.getNovelInfo(pathword).first() }
                        val book = response.mResults?.mNovel ?: continue
                        if (response.mCode != 200) continue
                        withContext(Dispatchers.IO) {
                            NovelDownloadStore.writeBookInfo(context, pathword, book.mName, book.mCover)
                        }
                        val updated = withContext(Dispatchers.IO) { novelRows(context) }
                        mRows = updated
                    } catch (cancelled: CancellationException) {
                        if (cancelled is kotlinx.coroutines.TimeoutCancellationException) continue
                        throw cancelled
                    } catch (_: Exception) {
                        // 断网/接口异常不影响已有卷的展示与阅读，下次刷新重试。
                    }
                }
            }
        }
    }

    /**
     * 漫画按作品聚合：一部作品一张卡片。
     *
     * 一话一张卡片会把同一部作品摊成多张，书架上只有一张卡片，两个页面看起来是两个不同的东西。
     * 卡片仅显示作品名和封面，点进详情页再查看已下载章节。
     */
    private fun comicRows(context: Context): List<Row> =
        ComicDownloadStore.listBookSummaries(context).map { book ->
            Row(
                mKey = book.bookUuid,
                mTitle = book.name.orEmpty().ifBlank { book.bookUuid },
                mCover = book.cover,
                mPathWord = book.pathWord.orEmpty(),
                mIsComic = true
            )
        }

    private fun novelRows(context: Context): List<Row> =
        NovelDownloadStore.listVolumes(context).map { volume ->
            Row(
                mKey = "${volume.mPathword}/${volume.mVolumeId}",
                mTitle = volume.mBookName ?: volume.mPathword,
                mCover = volume.mCover,
                mPathWord = volume.mPathword,
                mIsComic = false,
                mSubtitle = volume.mVolumeName
            )
        }

    /**
     * 打开详情页，与首页、书架点卡片一致。
     *
     * 漫画详情是导航图里的目的地，用 Activity 的控制器跳；小说详情是独立 Activity，
     * 按类名启动（module_book 不依赖 module_discover 里的调用方，只能用类名字符串）。
     */
    private fun openDetail(row: Row) {
        if (row.mPathWord.isBlank()) {
            toast(getString(R.string.book_download_detail_unavailable))
            return
        }
        when {
            row.mIsComic -> requireActivity().navigate(
                resId = com.crow.mangax.R.id.appComicInfoFragment,
                args = bundleOf(
                    MangaXStrings.PATH_WORD to row.mPathWord,
                    MangaXStrings.NAME to row.mTitle,
                    // 让详情页跳过详情、章节、阅读历史三次请求，只展示本地已有内容。
                    MangaXStrings.OFFLINE_ONLY to true
                )
            )

            else -> startActivity(
                Intent().apply {
                    setClassName(requireContext(), NOVEL_ACTIVITY)
                    putExtra(MangaXStrings.PATH_WORD, row.mPathWord)
                    putExtra(MangaXStrings.NAME, row.mTitle)
                }
            )
        }
    }

    /**
     * 删除一张卡片对应的全部缓存。
     *
     * 漫画卡片按作品聚合，所以删除的是该作品已下载的所有话；小说删除的是那一卷。
     */
    private fun delete(row: Row) {
        val key = "${row.mIsComic}:${row.mKey}"
        if (!mDeletingKeys.add(key)) return
        val context = requireContext().applicationContext
        // 删除属于用户已发起的操作，使用 Fragment 生命周期，避免销毁视图时中断删除。
        lifecycleScope.launch {
            try {
                val deleted = withContext(Dispatchers.IO) {
                    try {
                        if (row.mIsComic) {
                            ComicDownloadStore.deleteBook(context, row.mKey)
                        } else {
                            val parts = row.mKey.split("/", limit = 2)
                            parts.size == 2 && NovelDownloadStore.delete(context, parts[0], parts[1])
                        }
                    } catch (_: java.io.IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                }
                if (view != null) {
                    val message = if (deleted) R.string.book_download_deleted else R.string.book_download_delete_failed
                    toast(getString(message, row.mTitle))
                    refresh()
                }
            } finally {
                mDeletingKeys.remove(key)
            }
        }
    }

    /**
     * 一张卡片的数据。
     *
     * @param mKey 删除时定位存储用的键：漫画 `bookUuid`，小说 `pathword/volumeId`。
     * @param mIsComic 条目自身的类型，避免切换分栏期间按新分栏解释旧卡片。
     */
    data class Row(
        val mKey: String,
        val mTitle: String,
        /** 封面 URL，取自详情缓存；为 null 时显示默认图标。 */
        val mCover: String?,
        val mPathWord: String,
        val mIsComic: Boolean,
        val mSubtitle: String? = null,
    )

    private companion object {
        /** 小说详情是独立 Activity，按类名启动（本模块不依赖调用方模块）。 */
        const val NOVEL_ACTIVITY = "com.crow.module_book.ui.activity.NovelActivity"
    }
}
