package com.crow.module_book.ui.activity

import android.os.Bundle
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.ui.activity.BaseActivityImpl
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.theme.MangaXThemeHost
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.reader.novel.NovelAppearance
import com.crow.module_book.reader.novel.NovelReaderScreen
import com.crow.module_book.reader.novel.NovelSettingsSheet
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * 小说阅读器。
 *
 * 整屏 Compose：正文、工具栏、设置页都在一棵组合树里，所以改字号/字体/背景时
 * 只重组、不重建 Activity、不重新请求正文，滚动位置由 `LazyListState` 自己保持。
 *
 * 数据侧与旧实现一致：一个「卷」= 一个 txt 文件，目录接口给出每卷的行区间，
 * 进入时先读本地缓存（离线可读），未命中才下载并在首次阅读后落盘。
 */
class NovelReaderActivity : BaseActivityImpl() {

    /** 序列化卷信息写入缓存；与 baseJson 一致地忽略未知字段，避免服务端加字段时写失败。 */
    private val volumeJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mVm by viewModel<BookViewModel>()

    private var mPathWord: String = ""
    private var mBookName: String = ""
    private var mVolumeId: String = ""
    private var mInitialIndex: Int = 0

    /** Plain HTTP for the volume text file; the API client cannot reach CDN hosts. */
    private val textFetcher by lazy { ComicDownloader(applicationContext) }

    // ---- Compose 状态 ----
    private var mChapters by mutableStateOf<List<ChapterSlice>>(emptyList())
    private var mCurrentIndex by mutableIntStateOf(0)
    private var mLoading by mutableStateOf(true)
    private var mSettingsVisible by mutableStateOf(false)
    private var mFontId by mutableStateOf(ReaderSetting.mNovelFontId)
    private var mFontSize by mutableIntStateOf(ReaderSetting.mNovelFontSize)
    private var mBackground by mutableIntStateOf(ReaderSetting.mNovelBackground)
    private var mReaderTheme by mutableIntStateOf(ReaderSetting.mNovelTheme)

    private data class ChapterSlice(
        val mName: String,
        val mParagraphs: List<String>,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        // 主题要在 super.onCreate（内部 setContentView）之前定下来
        ReaderSetting.sync()
        MangaXThemeHost.applyTo(this)
        super.onCreate(savedInstanceState)
    }

    override fun getView(): View {
        mPathWord = intent.getStringExtra(EXTRA_PATH_WORD).orEmpty()
        mBookName = intent.getStringExtra(EXTRA_BOOK_NAME).orEmpty()
        mVolumeId = intent.getStringExtra(EXTRA_VOLUME_ID).orEmpty()
        mInitialIndex = intent.getIntExtra(EXTRA_CHAPTER_INDEX, 0)
        mFontId = ReaderSetting.mNovelFontId
        mFontSize = ReaderSetting.mNovelFontSize
        mBackground = ReaderSetting.mNovelBackground
        mReaderTheme = ReaderSetting.mNovelTheme

        return ComposeView(this).apply {
            setContent {
                val darkTheme = when (mReaderTheme) {
                    ReaderSetting.THEME_LIGHT -> false
                    ReaderSetting.THEME_DARK -> true
                    else -> isSystemDark()
                }
                MangaXTheme(darkTheme = darkTheme) {
                    // 背景色/文字色都由「背景」设置决定，且文字色按背景亮度选深浅，
                    // 所以浅底不会出现白字
                    val backgroundColor = NovelAppearance.backgroundColor(mBackground)
                    val textColor = NovelAppearance.textColor(mBackground)
                    val fontFamily = remember(mFontId) {
                        MangaXFontProvider.fontFamilyOf(
                            this@NovelReaderActivity,
                            MangaXFontCatalog.findOrSystem(mFontId),
                        )
                    }
                    val chapter = mChapters.getOrNull(mCurrentIndex)

                    Surface(modifier = Modifier.fillMaxSize()) {
                        NovelReaderScreen(
                            bookName = mBookName,
                            chapterTitle = chapter?.mName.orEmpty(),
                            chapterIndex = mCurrentIndex,
                            chapterCount = mChapters.size,
                            paragraphs = chapter?.mParagraphs.orEmpty(),
                            loading = mLoading,
                            fontFamily = fontFamily,
                            fontSize = mFontSize,
                            backgroundColor = backgroundColor,
                            textColor = textColor,
                            onBack = { finish() },
                            onPrev = { move(-1) },
                            onNext = { move(1) },
                            onOpenSettings = { mSettingsVisible = true },
                        )

                        NovelSettingsSheet(
                            visible = mSettingsVisible,
                            fontId = mFontId,
                            fontSize = mFontSize,
                            background = mBackground,
                            readerTheme = mReaderTheme,
                            onDismiss = { mSettingsVisible = false },
                            onFontIdChange = { value ->
                                ReaderSetting.saveNovelFontId(value)
                                mFontId = value
                            },
                            onFontSizeChange = { value ->
                                ReaderSetting.saveNovelFontSize(value)
                                mFontSize = ReaderSetting.mNovelFontSize
                            },
                            onBackgroundChange = { value ->
                                ReaderSetting.saveNovelBackground(value)
                                mBackground = value
                            },
                            onReaderThemeChange = { value ->
                                ReaderSetting.saveNovelTheme(value)
                                mReaderTheme = value
                            },
                        )
                    }
                }
            }
        }
    }

    override fun initData(savedInstanceState: Bundle?) = load()

    override fun initView(savedInstanceState: Bundle?) = Unit

    override fun initListener() = Unit

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** Fetches the volume, decodes its text file and slices every chapter. */
    private fun load() {
        lifecycleScope.launch {
            mLoading = true
            // 先看本地：已缓存的卷连目录接口都不用请求，断网也能读。
            // 章节行区间随正文一起存在 meta 里（NovelDownloadStore.save 时写入），所以这里能离线还原
            val cachedText = NovelDownloadStore.readText(this@NovelReaderActivity, mPathWord, mVolumeId)
            if (cachedText != null) {
                val cachedVolume = NovelDownloadStore.readMeta(this@NovelReaderActivity, mPathWord, mVolumeId)
                    ?.let { meta -> runCatching { volumeJson.decodeFromString(Volume.serializer(), meta) }.getOrNull() }
                if (cachedVolume != null) {
                    trace("offline: using cached volume length=${cachedText.length}")
                    renderVolume(cachedVolume, cachedText)
                    return@launch
                }
            }
            val catalogue = runCatching {
                val resp = mVm.getCatalogueOnce(mPathWord, mVolumeId).toDataNullable()
                if (resp == null || resp.mCode != 200) {
                    trace("catalogue code=${resp?.mCode} message=${resp?.mMessage?.take(80)}")
                    toast(resp?.mMessage?.takeIf { it.isNotBlank() }
                        ?: getString(com.crow.mangax.R.string.mangax_loading_error))
                    return@launch
                }
                resp.mResults
            }.getOrNull() ?: run {
                trace("catalogue unavailable")
                mLoading = false
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                return@launch
            }

            val volume = catalogue.volume
            if (volume == null) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mLoading = false
                return@launch
            }

            val address = volume.txtAddr.orEmpty()
            if (address.isBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mLoading = false
                return@launch
            }

            // 先看本地：已缓存的卷不再走网络，断网也能读。
            val cached = NovelDownloadStore.readText(this@NovelReaderActivity, mPathWord, mVolumeId)
            if (cached != null) {
                trace("using cached volume text, length=${cached.length}")
                renderVolume(volume, cached)
                return@launch
            }

            // One file per volume; each chapter is a line range inside it.
            val (text, reason) = textFetcher.fetchTextResult(address)
            trace("text length=${text?.length ?: -1} reason=$reason address=$address")
            if (text.isNullOrEmpty()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mLoading = false
                return@launch
            }

            // 首次在线阅读即落盘，下次进入同一卷直接读本地。
            val saved = NovelDownloadStore.save(
                context = this@NovelReaderActivity,
                pathword = mPathWord,
                volumeId = mVolumeId,
                text = text,
                // 卷信息随正文一起存：章节行区间都在里面，离线时不必再请求目录接口。
                meta = volumeJson.encodeToString(Volume.serializer(), volume)
            )
            trace("cached volume saved=$saved")

            renderVolume(volume, text)
        }
    }

    /** 把卷正文按各章行区间切片并渲染。 */
    private fun renderVolume(volume: Volume, text: String) {
        val lines = text.split('\n')
        val chapters = volume.contents.mapNotNull { entry ->
            val start = (entry.startLines ?: 0).coerceIn(0, lines.size)
            val end = entry.endLines.coerceIn(start, lines.size)
            val body = lines.subList(start, end)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (body.isEmpty()) null else ChapterSlice(entry.name.trim(), body)
        }

        mLoading = false
        if (chapters.isEmpty()) {
            trace("no chapters after slicing: lines=${lines.size} contents=${volume.contents.size}")
            toast(getString(com.crow.mangax.R.string.mangax_loading_error))
            return
        }
        mChapters = chapters
        mCurrentIndex = mInitialIndex.coerceIn(0, chapters.lastIndex)
    }

    private fun move(delta: Int) {
        val target = mCurrentIndex + delta
        if (target !in mChapters.indices) {
            toast(if (delta < 0) getString(R.string.book_first_chapter)
            else getString(R.string.book_last_chapter))
            return
        }
        mCurrentIndex = target
    }

    /** Debug-only trace; the device harness filters on this tag. */
    private fun trace(message: String) {
        if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxNovel", message)
    }

    companion object {
        const val EXTRA_PATH_WORD = "path_word"
        const val EXTRA_BOOK_NAME = "book_name"
        const val EXTRA_VOLUME_ID = "volume_id"
        const val EXTRA_CHAPTER_INDEX = "chapter_index"
    }
}
