package com.crow.module_anime.ui.activity

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.crow.base.tools.extensions.BaseWindowSize
import com.crow.base.tools.extensions.immersionFullScreen
import com.crow.base.tools.extensions.immersionFullView
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.immerureCutoutCompat
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.base.ui.viewmodel.doOnErrorInline
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.module_anime.databinding.AnimeActivityBinding
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.video.AnimeVideoResp
import com.crow.module_anime.ui.helper.PlaybackLifecycle
import com.crow.module_anime.ui.helper.isPlaybackUrl
import com.crow.module_anime.ui.helper.matchesPlaybackRequest
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

class AnimeActivity : BaseMviActivity<AnimeActivityBinding>() {
    /**
     * Static Area
     *
     * 2023-10-15 14:51:01 周日 下午
     */
    companion object {
        const val ANIME_CHAPTER_UUIDS = "UUIDS"
        const val ANIME_CHAPTER_UUID_POSITION = "POSITION"
    }

    /**
     * 章节UUID列表
     *
     * 2023-10-15 13:07:31 周日 下午
     */
    private lateinit var mChapterUUIDS: List<String>

    /**
     * 番剧路径词
     *
     * 2023-10-15 13:07:40 周日 下午
     */
    private lateinit var mPathword: String

    /**
     * 番名
     *
     * 2023-10-15 13:07:47 周日 下午
     */
    private lateinit var mName: String

    /**
     * 番剧UUID 位置
     *
     * 2023-10-15 14:30:35 周日 下午
     */
    private var mPos: Int = 0

    /**
     * WindowInset For immersure or systembar
     *
     * 2023-10-15 14:52:05 周日 下午
     */
    private val mWindowInsetsCompat: WindowInsetsControllerCompat by lazy { WindowInsetsControllerCompat(window, mBinding.root) }

    private var mPlayer: ExoPlayer? = null
    private val playback = PlaybackLifecycle()
    private var pendingVideo: AnimeVideoResp? = null
    private var pendingFailure = false
    private var videoRequestId: Any? = null

    /**
     * AnimeViewModel
     *
     * 2023-10-15 12:09:27 周日 下午
     */
    private val mVM by viewModel<AnimeViewModel>()

    /**
     * VB
     *
     * 2023-10-15 13:08:37 周日 下午
     */
    override fun getViewBinding() = AnimeActivityBinding.inflate(layoutInflater)

    /**
     * Lifecycle onCreate
     *
     * 2023-10-15 14:50:46 周日 下午
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        val ids = runCatching { toTypeEntity<List<String>>(intent.getStringExtra(ANIME_CHAPTER_UUIDS)) }.getOrNull()
        mChapterUUIDS = ids.orEmpty()
        mPathword = intent.getStringExtra(MangaXStrings.PATH_WORD).orEmpty()
        mName = intent.getStringExtra(MangaXStrings.NAME).orEmpty()
        mPos = intent.getIntExtra(ANIME_CHAPTER_UUID_POSITION, 0)
        val valid =
            mChapterUUIDS.getOrNull(mPos)?.isNotBlank() == true &&
                mPathword.isNotBlank() && mName.isNotBlank()
        if (!valid) mChapterUUIDS = emptyList()
        super.onCreate(savedInstanceState)
        if (!valid) {
            toast(getString(mangaR.string.mangax_loading_error))
            finish()
            return
        }

        if (savedInstanceState != null) {
            mPosition = savedInstanceState.getLong("POSITION")
            playback.restore(savedInstanceState.getBoolean("PLAY_WHEN_READY", true))
        }

        immersionFullView(window)
        immerureCutoutCompat(window)

        // 手机进播放器默认横屏；平板/折叠屏不锁方向。
        // 大屏上锁横屏会被系统信箱化：竖持时窗口按横屏比例居中，上下留黑边。
        if (!BaseWindowSize.isLargeScreen(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    override fun onDestroy() {
        playback.destroy()
        pendingVideo = null
        mPlayer?.let { player ->
            mBinding.playerView.player = null
            player.release()
        }
        mPlayer = null
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val player = mPlayer
        if (player != null) mPosition = player.contentPosition.coerceAtLeast(0L)
        outState.putLong("POSITION", mPosition)
        outState.putBoolean(
            "PLAY_WHEN_READY",
            playback.playIntent(player?.playWhenReady, player?.playbackState == Player.STATE_ENDED),
        )
    }

    var mPosition = 0L

    override fun onResume() {
        super.onResume()
        playback.foreground()
        val video = pendingVideo
        if (video != null) {
            pendingVideo = null
            loadVideo(video)
        } else if (pendingFailure && playback.acceptsResult) {
            showVideoFailure()
        } else {
            mPlayer?.let { player ->
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                if (playback.shouldPlay && player.playbackState != Player.STATE_ENDED) {
                    player.play()
                } else {
                    player.pause()
                }
            }
        }
    }

    override fun onPause() {
        val player = mPlayer
        if (player != null) mPosition = player.contentPosition.coerceAtLeast(0L)
        playback.background(player?.playWhenReady, player?.playbackState == Player.STATE_ENDED)
        player?.pause()
        super.onPause()
    }

    override fun onStop() {
        // 真正离开前台后才停止加载，短暂失焦时保留缓冲与画面。
        mPlayer?.let { player ->
            if (player.playbackState != Player.STATE_ENDED) player.stop()
        }
        super.onStop()
    }

    /**
     * 初始化视图
     *
     * 2023-10-15 14:50:36 周日 下午
     */
    @androidx.media3.common.util.UnstableApi
    override fun initView(savedInstanceState: Bundle?) {
        if (mChapterUUIDS.isEmpty()) return

        // 竖屏铺满宽度、横屏铺满高度；用 Configuration 判断而不是 requestedOrientation：
        // 大屏上不再主动请求方向，requestedOrientation 会一直是 UNSPECIFIED
        if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            mBinding.playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
        } else {
            mBinding.playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
        }

        // 全屏
        immersionFullScreen(mWindowInsetsCompat)

        // 沉浸式边距
        immersionPadding(mBinding.root) { view, insets, _ ->
            mBinding.playerView.updatePadding(top = insets.top, bottom = insets.bottom)
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin = insets.right
            }
        }
    }

    /**
     * 初始化监听器
     *
     * 2023-10-15 14:50:27 周日 下午
     */
    @Suppress("DEPRECATION")
    @androidx.media3.common.util.UnstableApi
    override fun initListener() {
        if (mChapterUUIDS.isEmpty()) return

        mBinding.back.setClickListener { finish() }

        // PlayerView可见性监听
        mBinding.playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener {
                mBinding.back.isVisible = mBinding.playerView.isControllerFullyVisible
            },
        )

        // 设置全屏的按钮
        mBinding.playerView.setControllerOnFullScreenModeChangedListener { isProtranit ->

            // 大屏上不主动请求方向：请求与屏幕方向相反的方向会让系统把窗口信箱化。
            // 平板/折叠屏的播放页跟随设备方向即可。
            if (BaseWindowSize.isLargeScreen(this)) {
                return@setControllerOnFullScreenModeChangedListener
            }

            requestedOrientation = if (isProtranit) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    /**
     * 初始化数据
     *
     * 2023-10-15 14:50:19 周日 下午
     */
    override fun initData(savedInstanceState: Bundle?) {
        if (mChapterUUIDS.isEmpty()) return

        val requestId = Any()
        videoRequestId = requestId
        mVM.input(AnimeIntent.AnimeVideoIntent(mPathword, mChapterUUIDS[mPos], requestId = requestId))
    }

    /**
     * 初始化观察者
     *
     * 2023-10-15 14:50:10 周日 下午
     */
    override fun initObserver(savedInstanceState: Bundle?) {
        if (mChapterUUIDS.isEmpty()) return
        mVM.onOutput { intent ->
            when (intent) {
                is AnimeIntent.AnimeVideoIntent -> {
                    if (!matchesPlaybackRequest(videoRequestId, intent.requestId) ||
                        intent.pathword != mPathword || intent.chapterUUID != mChapterUUIDS.getOrNull(mPos)
                    ) {
                        return@onOutput
                    }
                    intent.mViewState
                        .doOnErrorInline { _, _ -> showVideoFailure() }
                        .doOnSuccess {
                            val video = intent.video
                            if (video == null) showVideoFailure() else loadVideo(video)
                        }
                }
            }
        }
    }

    private fun showVideoFailure() {
        if (!playback.acceptsResult || pendingVideo != null || isFinishing || isDestroyed) return
        pendingFailure = true
        if (playback.isForeground) {
            toast(getString(mangaR.string.mangax_loading_error))
            finish()
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun loadVideo(video: AnimeVideoResp) {
        if (isFinishing || isDestroyed || !playback.acceptsResult || pendingVideo != null) return
        if (!isPlaybackUrl(video.mChapter.mVideo)) {
            showVideoFailure()
            return
        }
        if (!playback.isForeground) {
            // 后台到达的地址暂存，直到前台才创建媒体源。
            pendingVideo = video
            return
        }
        if (!playback.bind()) return
        pendingFailure = false
        try {
            val player =
                ExoPlayer
                    .Builder(this)
                    .setAudioAttributes(AudioAttributes.DEFAULT, true)
                    .setHandleAudioBecomingNoisy(true)
                    .build()
            mPlayer = player
            mBinding.playerView.player = player
            player.addListener(
                object : Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        if (!isFinishing && !isDestroyed && playback.isForeground) {
                            toast(getString(mangaR.string.mangax_loading_error))
                            finish()
                        }
                    }
                },
            )
            player.setMediaItem(MediaItem.fromUri(Uri.parse(video.mChapter.mVideo)))
            player.seekTo(mPosition)
            player.prepare()
            if (playback.shouldPlay) player.play() else player.pause()
        } catch (_: Exception) {
            toast(getString(mangaR.string.mangax_loading_error))
            finish()
        }
    }
}
