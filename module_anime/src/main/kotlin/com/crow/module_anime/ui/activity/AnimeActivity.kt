package com.crow.module_anime.ui.activity

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.crow.base.tools.extensions.BaseWindowSize
import com.crow.base.tools.extensions.immersionFullScreen
import com.crow.base.tools.extensions.immersionFullView
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.immerureCutoutCompat
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.module_anime.databinding.AnimeActivityBinding
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.video.AnimeVideoResp
import com.crow.module_anime.ui.helper.GestureHelper
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import kotlin.math.max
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
     * Activitiy GestureHelper （手势处理）
     *
     * 2023-10-15 14:47:15 周日 下午
     */
    private lateinit var mGestureHelper: GestureHelper

    /**
     * WindowInset For immersure or systembar
     *
     * 2023-10-15 14:52:05 周日 下午
     */
    private val mWindowInsetsCompat: WindowInsetsControllerCompat by lazy { WindowInsetsControllerCompat(window, mBinding.root) }

    /**
     * 播放器实例
     *
     * 2023-10-15 13:08:24 周日 下午
     */
    private val mPlayer by lazy { ExoPlayer.Builder(this).build() }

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
        val valid = mChapterUUIDS.getOrNull(mPos)?.isNotBlank() == true &&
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
        super.onDestroy()
        mPlayer.stop()
        mPlayer.release()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("POSITION", mPosition)
    }

    var mPosition = 0L
    override fun onPause() {
        super.onPause()
        mBinding.playerView.player?.apply {
            mPosition = max(0L, contentPosition ?: 0L);
        }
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


        // 初始化Playerview
        mBinding.playerView.player = mPlayer

        // 全屏
        immersionFullScreen(mWindowInsetsCompat)

        // 沉浸式边距
        immersionPadding(mBinding.root) { view, insets, _ ->
//            mBinding.topbar.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = insets.top }
            mBinding.playerView.updatePadding(top = insets.top, bottom = insets.bottom)
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin = insets.right
            }
        }

        // 沉浸式状态栏和工具栏
        // immersionBarStyle()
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
        mBinding.playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { value ->
            mBinding.back.isVisible = mBinding.playerView.isControllerFullyVisible
            /*if (mBinding.playerView.isControllerFullyVisible) {
                transitionBar(false)
            } else {
                transitionBar(true)
            }*/
        })

        // 初始化GestureHelper
//        mGestureHelper =  GestureHelper(this, this)

        // 设置全屏的按钮
        mBinding.playerView.setControllerOnFullScreenModeChangedListener { isProtranit ->

            // 大屏上不主动请求方向：请求与屏幕方向相反的方向会让系统把窗口信箱化。
            // 平板/折叠屏的播放页跟随设备方向即可。
            if (BaseWindowSize.isLargeScreen(this)) {
                return@setControllerOnFullScreenModeChangedListener
            }

            requestedOrientation = if(isProtranit) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

/*            when(resources.configuration.orientation) {

                // 横屏 -> 竖屏
                Configuration.ORIENTATION_LANDSCAPE -> resources.configuration.orientation = Configuration.ORIENTATION_PORTRAIT

                // 竖屏 -> 横屏
                Configuration.ORIENTATION_PORTRAIT -> resources.configuration.orientation = Configuration.ORIENTATION_LANDSCAPE
            }*/
        }
    }

    /**
     * 初始化数据
     *
     * 2023-10-15 14:50:19 周日 下午
     */
    override fun initData(savedInstanceState: Bundle?) {
        if (mChapterUUIDS.isEmpty()) return

        mVM.input(AnimeIntent.AnimeVideoIntent(mPathword, mChapterUUIDS[mPos]))
    }

    /**
     * 初始化观察者
     *
     * 2023-10-15 14:50:10 周日 下午
     */
    override fun initObserver(savedInstanceState: Bundle?) {
        if (mChapterUUIDS.isEmpty()) return
        mVM.onOutput { intent ->
            when(intent) {
                is AnimeIntent.AnimeVideoIntent -> {
                    intent.mViewState
                        .doOnSuccess {
                            loadVideo(intent.video ?: return@doOnSuccess)
                        }
                }
            }
        }
    }

    /**
     * Activity Event onTouch
     *
     * 2023-07-07 23:56:56 周五 下午
     */
/*    override fun onTouch(area: Int, ev: MotionEvent) {
        transitionBar(mBinding.topbar.isVisible)
    }*/

    /**
     * Activity Event dispatchTouchEvent
     *
     * 2023-07-07 23:57:39 周五 下午
     */
/*    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val hasTopbar = hasGlobalPoint(mBinding.topbar, ev.rawX.toInt(), ev.rawY.toInt())
        val hasControllerView = hasGlobalPoint(mBinding.playerView.findViewById<PlayerControlView>(androidx.media3.ui.R.id.exo_controller), ev.rawX.toInt(), ev.rawY.toInt())
        mGestureHelper.dispatchTouchEvent(ev, hasTopbar && hasControllerView)
        return super.dispatchTouchEvent(ev)
    }*/

    /**
     * TransitionBar With Animation
     *
     * 2023-10-15 14:49:27 周日 下午
     */
/*    private fun transitionBar(isHide: Boolean) {
        val transition = TransitionSet()
            .setDuration(BASE_ANIM_300L)
            .addTransition(Slide(Gravity.TOP))
            .addTarget(mBinding.topbar)
        TransitionManager.beginDelayedTransition(mBinding.root, transition)
        mBinding.topbar.isGone = isHide
        mWindowInsetsCompat.isAppearanceLightStatusBars = !mDarkMode
        mWindowInsetsCompat.isAppearanceLightNavigationBars = !mDarkMode
        if (isHide) {
            immersionFullScreen(mWindowInsetsCompat)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            mWindowInsetsCompat.show(WindowInsetsCompat.Type.systemBars())
        }
    }*/

    /**
     * 加载视频
     *
     * 2023-10-15 14:49:33 周日 下午
     */
    private fun loadVideo(video: AnimeVideoResp) {
        mPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(video.mChapter.mVideo)))
        mPlayer.seekTo(mPosition)
        mPlayer.prepare()
        mPlayer.play()
    }

    /**
     * 退出Activity
     *
     * 2023-10-15 14:49:44 周日 下午
     */


    /**
     * 沉浸式工具栏、导航栏、状态栏样式
     *
     * 2023-10-15 15:00:57 周日 下午
     */
/*    private fun immersionBarStyle() {
        (mBinding.topbar.background as MaterialShapeDrawable).apply {
            elevation = resources.getDimension(baseR.dimen.base_dp3)
            alpha = 242
            val color = ColorUtils.setAlphaComponent(resolvedTintColor, alpha)
            window.statusBarColor = color
            window.navigationBarColor = color
        }
    }*/
}
