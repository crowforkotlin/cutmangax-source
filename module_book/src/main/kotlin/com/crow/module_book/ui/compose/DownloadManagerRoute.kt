@file:Suppress("FunctionName")

package com.crow.module_book.ui.compose

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.base.tools.extensions.toast
import com.crow.module_book.R

/**
 * 下载管理页的路由串。
 *
 * 抽屉入口直接往这个目的地跳，外壳按 route 字符串判断是否显示底栏，
 * 所以它必须和抽屉里的常量是同一个字面量，不能各写一份。
 */
const val BASE = "download"

/**
 * 下载管理页的 Compose Route：磁盘上已经存了什么。
 *
 * 版式与书架一致：顶部两个分栏切换类型，下方网格卡片。漫画一部作品一张卡片，
 * 小说一卷一张卡片。目录扫描与删除在 IO 线程执行，界面只接收扫描结果。
 *
 * 导航全部上抛：漫画详情与小说详情分别由外壳接到自己的目的地，Route 里不碰 NavController，
 * 这样 Route 本身不依赖外层用的是 Navigation、Activity 还是别的宿主。
 */
@Composable
fun DownloadManagerRoute(
    onBack: () -> Unit,
    /** 漫画详情：offlineOnly 为 true 时详情页只读本地缓存，不再发详情/章节/历史三次请求 */
    onComicInfo: (name: String, pathword: String, offlineOnly: Boolean) -> Unit,
    /** 小说详情：小说页只认 pathword 与书名，没有离线开关 */
    onNovelInfo: (name: String, pathword: String) -> Unit,
    /** 小说卡片：直接打开已缓存的卷（离线可读），不走联网详情页 */
    onNovelVolume: (name: String, pathword: String, volumeId: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: BookViewModel = koinViewModel()

    // 分栏是 0 = 漫画、1 = 小说，与 [DownloadManagerScreen] 的 tab 下标同一套编号。
    // 用 rememberSaveable：进详情页再返回时目的地会被重新组合，普通 remember 会把分栏丢回漫画。
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var isEmpty by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    // 两个分栏各留一份缓存：切栏时先用缓存顶上，左右滑动的动画才有内容可滑
    var comicCache by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    var novelCache by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }

    // 正在删除的条目：长按没有二次确认，同步期间再按一次不能并发删同一份目录
    val deletingKeys = remember { mutableSetOf<String>() }

    /** 当前刷新任务；切分栏要取消它，否则旧分栏的扫描结果晚到会盖掉新分栏 */
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    fun comicRows(appContext: Context): List<DownloadRow> =
        ComicDownloadStore.listBookSummaries(appContext).map { book ->
            DownloadRow(
                key = book.bookUuid,
                title = book.name.orEmpty().ifBlank { book.bookUuid },
                cover = book.cover,
                pathword = book.pathWord.orEmpty(),
                isComic = true,
            )
        }

    fun novelRows(appContext: Context): List<DownloadRow> =
        NovelDownloadStore.listVolumes(appContext).map { volume ->
            DownloadRow(
                key = "${volume.mPathword}/${volume.mVolumeId}",
                title = volume.mBookName ?: volume.mPathword,
                cover = volume.mCover,
                pathword = volume.mPathword,
                isComic = false,
                subtitle = volume.mVolumeName,
                volumeId = volume.mVolumeId,
            )
        }

    fun refresh() {
        val appContext = context.applicationContext
        val comicTab = tabIndex == 0
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val scanned = withContext(Dispatchers.IO) {
                if (comicTab) comicRows(appContext) else novelRows(appContext)
            }
            isEmpty = scanned.isEmpty()
            rows = scanned
            if (comicTab) comicCache = scanned else novelCache = scanned
            if (comicTab) return@launch

            // 先显示本地条目，再按作品补齐早期下载缺的作品名与封面；
            // 这一步失败只影响卡片文案，已下卷仍可阅读，留给下次刷新重试。
            val missing = withContext(Dispatchers.IO) {
                NovelDownloadStore.listVolumes(appContext)
                    .filter { it.mBookName.isNullOrBlank() || it.mCover.isNullOrBlank() }
                    .map { it.mPathword }
                    .distinct()
            }
            for (pathword in missing) {
                try {
                    val response = withTimeout(12_000L) { vm.repository.getNovelInfo(pathword).first() }
                    if (response.mCode != 200) continue
                    val book = response.mResults.mNovel ?: continue
                    withContext(Dispatchers.IO) {
                        NovelDownloadStore.writeBookInfo(appContext, pathword, book.mName, book.mCover)
                    }
                    rows = withContext(Dispatchers.IO) { novelRows(appContext) }
                } catch (cancelled: CancellationException) {
                    // 超时只是这一卷放弃；离开页面或切分栏的取消要继续上抛，否则协程不会停下
                    if (cancelled is TimeoutCancellationException) continue
                    throw cancelled
                } catch (_: Exception) {
                    // 断网、接口异常都不该中断补齐：继续下一卷
                }
            }
        }
    }

    /**
     * 打开详情页，与书架点卡片一致。
     *
     * 下载管理里的条目都是本地缓存，漫画详情必须带 offlineOnly：不带的话详情页会去请求
     * 详情、章节、阅读历史，断网时进去只有空白和错误层。
     */
    fun openDetail(row: DownloadRow) {
        if (row.pathword.isBlank()) {
            toast(context.getString(R.string.book_download_detail_unavailable))
            return
        }
        if (row.isComic) {
            onComicInfo(row.title, row.pathword, true)
        } else if (row.volumeId.isNotBlank()) {
            // 卷已缓存：直接进阅读器，断网也能读
            onNovelVolume(row.title, row.pathword, row.volumeId)
        } else {
            onNovelInfo(row.title, row.pathword)
        }
    }

    /**
     * 删除一张卡片对应的全部缓存。
     *
     * 漫画卡片按作品聚合，删的是该作品已下载的所有话；小说删的是那一卷。
     * 删完重新扫描磁盘，而不是只从内存列表里去掉一项：卡片标题与封面都取自磁盘，
     * 只改内存会与下次进入页面看到的内容不一致。
     */
    fun delete(row: DownloadRow) {
        val key = "${row.isComic}:${row.key}"
        if (!deletingKeys.add(key)) return
        val appContext = context.applicationContext
        scope.launch {
            try {
                val deleted = withContext(Dispatchers.IO) {
                    try {
                        if (row.isComic) {
                            ComicDownloadStore.deleteBook(appContext, row.key)
                        } else {
                            val parts = row.key.split("/", limit = 2)
                            parts.size == 2 && NovelDownloadStore.delete(appContext, parts[0], parts[1])
                        }
                    } catch (_: java.io.IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                }
                val message = if (deleted) R.string.book_download_deleted else R.string.book_download_delete_failed
                toast(context.getString(message, row.title))
                refresh()
            } finally {
                deletingKeys.remove(key)
            }
        }
    }

    // 首次进入要自己扫一次：返回上一级再进来时目的地是重新组合的，只有这一次能保证数据就绪；
    // 从别的页面回到本页时由下面的 ON_RESUME 补上。
    LaunchedEffect(Unit) { refresh() }

    // onResume 等价：从详情页返回、或有别的页面写入了新下载后回来，磁盘内容可能已经变了。
    // 手写 LifecycleEventObserver：module_book 的依赖清单里没有 lifecycle-runtime-compose，
    // LifecycleEventEffect 之类的 Compose 版生命周期 API 不可用。
    val activity = context as? AppCompatActivity
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
            // 页面已销毁，扫描与补齐都没有接收者了；不取消会继续占用网络与磁盘
            refreshJob?.cancel()
            refreshJob = null
        }
    }

    MangaXTheme {
        DownloadManagerScreen(
            tab = tabIndex,
            isEmpty = isEmpty,
            onBack = onBack,
            onTabChange = { position ->
                if (position != tabIndex) {
                    tabIndex = position
                    // 先用该栏上一轮的缓存顶上：否则切换瞬间两边渲染的是同一份旧数据，
                    // 左右滑动的动画看上去像没生效
                    rows = if (position == 0) comicCache else novelCache
                    refresh()
                }
            },
            list = {
                // 漫画 / 小说两栏按左右滑动切换，方向随栏位下标
                TabSlideContent(selectedIndex = tabIndex, modifier = Modifier.fillMaxSize()) {
                    // 列数按窗口宽度算：手机上挤成一条缝和把卡片拉成巨幅都是不能接受的
                    LazyVerticalGrid(
                        columns = MangaXGrid.resolveCells(LocalConfiguration.current),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                    ) {
                        items(rows, key = { it.key }) { row ->
                            DownloadCard(
                                state = DownloadCardUiState(
                                    title = row.title,
                                    subtitle = row.subtitle,
                                    cover = row.cover,
                                ),
                                onClick = { openDetail(row) },
                                onLongClick = { delete(row) },
                            )
                        }
                    }
                }
            },
        )
    }
}

/**
 * 一张卡片的数据。
 *
 * @param key 删除时定位存储用的键：漫画 `bookUuid`，小说 `pathword/volumeId`。
 * @param isComic 条目自身的类型，避免切换分栏期间按新分栏解释旧卡片。
 * @param cover 封面 URL，取自详情缓存；为 null 时卡片显示占位色块。
 * @param subtitle 小说卷名；漫画没有这一行。
 */
private data class DownloadRow(
    val key: String,
    val title: String,
    val cover: String?,
    val pathword: String,
    val isComic: Boolean,
    val subtitle: String? = null,
    /** 小说卷才有的卷 id：用于从缓存直接打开阅读器 */
    val volumeId: String = "",
)
