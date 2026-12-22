@file:Suppress("ClickableViewAccessibility")

package com.crow.module_lolicon.ui.fragment

import android.annotation.SuppressLint
import android.os.Bundle
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.Slide
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.Choreographer
import android.view.GestureDetector
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import coil3.decode.ImageSource
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.immersionFullScreen
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.config.MangaXCatlogConfig.mDarkMode
import com.crow.module_lolicon.databinding.FragmentLoliconBinding
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.google.android.material.shape.MaterialShapeDrawable

class LoliconFragment :
    BaseMviFragment<FragmentLoliconBinding>(),
    Choreographer.FrameCallback {
    /**
     * WindowInset For immersure or systembar
     *
     * 2023-07-07 23:53:58 周五 下午
     */
    private val mWindowInsetsCompat: WindowInsetsControllerCompat by lazy {
        WindowInsetsControllerCompat(requireActivity().window, mBinding.root)
    }

    private val mGestureDetector by lazy {
        GestureDetector(
            mContext,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    transitionBar(mBinding.topbar.isVisible)
                    return true
                }

                override fun onDoubleTap(e: MotionEvent): Boolean = super.onDoubleTap(e)
            },
        )
    }

    override fun getViewBinding(inflater: LayoutInflater) = FragmentLoliconBinding.inflate(layoutInflater)

    override fun initView(savedInstanceState: Bundle?) {
        immersionPadding(mBinding.root) { v, instes, _ ->
            mBinding.topbar.updatePadding(top = instes.top)
            mBinding
        }

        mBinding.subImage.addOnImageEventListener(
            object : OnImageEventListener {
                override fun onImageLoaded() {}

                override fun onPreviewLoadError(e: Throwable) {}

                override fun onPreviewReleased() {}

                override fun onTileLoadError(e: Throwable) {}

                override fun onImageLoadError(e: Throwable) { }

                override fun onReady() {
                    mBinding.subImage.apply {
                        minimumScaleType = SubsamplingScaleImageView.SCALE_TYPE_CUSTOM
                        val scale =
                            2f *
                                maxOf(
                                    width / sWidth.toFloat(),
                                    height / sHeight.toFloat(),
                                )
                        maxScale = scale
                        doubleTapZoomScale = scale
                        resetScaleAndCenter()
                    }
                }
            },
        )
        mBinding.subImage.setImage(
            com.davemorrissey.labs.subscaleview.ImageSource
                .Resource(com.crow.mangax.R.drawable.base_icon_app),
        )
    }

    override fun initListener() {
        mBinding.subImage.setOnTouchListener { v, event ->
            mGestureDetector.onTouchEvent(event)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
    }

    override fun onDestroyView() {
        super.onDestroyView()
    }

    /**
     * TransitionBar With Animation
     *
     * 2023-09-01 22:43:35 周五 下午
     */
    private fun transitionBar(isHide: Boolean) {
        val transition =
            TransitionSet()
                .setDuration(BASE_ANIM_300L)
                .addTransition(Slide(Gravity.TOP).addTarget(mBinding.topbar))
                .addTransition(ChangeBounds())
        TransitionManager.beginDelayedTransition(mBinding.root, transition)
        mBinding.topbar.isGone = isHide
        mWindowInsetsCompat.isAppearanceLightStatusBars = !mDarkMode
        mWindowInsetsCompat.isAppearanceLightNavigationBars = !mDarkMode
        if (isHide) {
            immersionFullScreen(mWindowInsetsCompat)
        } else {
            mWindowInsetsCompat.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
