package com.crow.module_book.ui.activity

import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.R
import com.crow.module_book.databinding.BookActivityNovelReaderBinding
import com.crow.module_book.model.resp.NovelCatelogueResp
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.ui.adapter.novel.NovelTextRvAdapter
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * Plain novel reader.
 *
 * The framework had no reader for novels: tapping a chapter showed
 * "很抱歉暂未开发完成…". The content is a single text file per volume, sliced by the
 * line range each chapter declares, so this activity fetches that file once, keeps
 * every chapter's slice in memory, and pages through them with prev/next.
 *
 * The text file is served from a CDN with a legacy encoding (GBK for most volumes);
 * decoding is therefore done by the same helper the rest of the app uses.
 */
class NovelReaderActivity : BaseMviActivity<BookActivityNovelReaderBinding>() {

    /** 序列化卷信息写入缓存；与 baseJson 一致地忽略未知字段，避免服务端加字段时写失败。 */
    private val volumeJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mVm by viewModel<BookViewModel>()
    private var mAdapter: NovelTextRvAdapter? = null
    private var mPathWord: String = ""
    private var mBookName: String = ""
    private var mVolumeId: String = ""
    private var mCurrentIndex: Int = 0
    private var mChapters: MutableList<ChapterSlice> = mutableListOf()

    /** Plain HTTP for the volume text file; the API client cannot reach CDN hosts. */
    private val textFetcher by lazy { ComicDownloader(applicationContext) }

    override fun getViewBinding(): BookActivityNovelReaderBinding =
        BookActivityNovelReaderBinding.inflate(layoutInflater)

    private data class ChapterSlice(
        val mName: String,
        val mIndex: Int,
        val mParagraphs: List<String>
    )

    override fun initData(savedInstanceState: Bundle?) {
        mPathWord = intent.getStringExtra(EXTRA_PATH_WORD).orEmpty()
        mBookName = intent.getStringExtra(EXTRA_BOOK_NAME).orEmpty()
        mVolumeId = intent.getStringExtra(EXTRA_VOLUME_ID).orEmpty()
        mCurrentIndex = intent.getIntExtra(EXTRA_CHAPTER_INDEX, 0)
        mBinding.topAppbar.title = mBookName
        load()
    }

    override fun initView(savedInstanceState: Bundle?) {
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top, bottom = insets.bottom)
        }
        mAdapter = NovelTextRvAdapter()
        mBinding.recycler.apply {
            layoutManager = LinearLayoutManager(this@NovelReaderActivity)
            adapter = mAdapter
        }
    }

    override fun initListener() {
        mBinding.topAppbar.navigateIconClickGap { finish() }
        mBinding.previous.setOnClickListener { move(-1) }
        mBinding.next.setOnClickListener { move(1) }
    }

    /** Fetches the volume, decodes its text file and slices every chapter. */
    private fun load() {
        lifecycleScope.launch {
            mBinding.loading.visibility = View.VISIBLE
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
                // The converter already typed this field (`MangaXResultResp<NovelCatelogueResp>`),
                // so `mResults` is the model itself, not a tree to coerce again.
                val parsed = resp.mResults
                trace(
                    "catalogue parsed=${parsed != null} volume=${parsed?.volume?.report()} " +
                        "resultsClass=${resp.mResults::class.java.simpleName}"
                )
                parsed
            }.getOrNull() ?: run {
                trace("catalogue unavailable")
                mBinding.loading.visibility = View.GONE
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                return@launch
            }

            val volume = catalogue.volume
            if (volume == null) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mBinding.loading.visibility = View.GONE
                return@launch
            }

            val address = volume.txtAddr.orEmpty()
            if (address.isBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mBinding.loading.visibility = View.GONE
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
                mBinding.loading.visibility = View.GONE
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
    private fun renderVolume(volume: com.crow.module_book.model.resp.novel_catelogue.Volume, text: String) {
        val lines = text.split('\n')
        mChapters = volume.contents.mapNotNull { entry ->
            val start = (entry.startLines ?: 0).coerceIn(0, lines.size)
            val end = entry.endLines.coerceIn(start, lines.size)
            val body = lines.subList(start, end)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (body.isEmpty()) null else ChapterSlice(entry.name.trim(), entry.contentType, body)
        }.toMutableList()

        mBinding.loading.visibility = View.GONE
        if (mChapters.isEmpty()) {
            trace("no chapters after slicing: lines=${lines.size} contents=${volume.contents.size}")
            toast(getString(com.crow.mangax.R.string.mangax_loading_error))
            return
        }
        mCurrentIndex = mCurrentIndex.coerceIn(0, mChapters.lastIndex)
        render()
    }

    private fun move(delta: Int) {
        val target = mCurrentIndex + delta
        if (target !in mChapters.indices) {
            toast(if (delta < 0) getString(R.string.book_first_chapter)
            else getString(R.string.book_last_chapter))
            return
        }
        mCurrentIndex = target
        render()
    }

    private fun render() {
        val chapter = mChapters[mCurrentIndex]
        mBinding.topAppbar.subtitle = chapter.mName
        mBinding.recycler.scrollToPosition(0)
        mAdapter?.submit(chapter.mName, chapter.mParagraphs)
        // 首次进入时 RecyclerView 还没完成测量，提交后同一帧内刷新会显示空白；
        // 等一帧再强制刷新一次，避免「切到下一章才出现正文」
        mBinding.recycler.post {
            mBinding.recycler.scrollToPosition(0)
            mAdapter?.notifyDataSetChanged()
        }
        mBinding.progress.text = getString(
            R.string.book_reader_progress, mCurrentIndex + 1, mChapters.size
        )
        mBinding.previous.isEnabled = mCurrentIndex > 0
        mBinding.next.isEnabled = mCurrentIndex < mChapters.lastIndex
    }


    private fun Any?.report(): String = when (this) {
        null -> "null"
        else -> this::class.java.simpleName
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
