package com.crow.module_book.ui.fragment.comic

import android.animation.Animator
import android.animation.ValueAnimator
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import androidx.annotation.IdRes
import androidx.core.graphics.ColorUtils
import androidx.core.os.bundleOf
import androidx.core.view.WindowCompat
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.interval
import com.crow.base.ui.fragment.BaseMviBottomSheetDialogFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.module_book.databinding.BookFragmentComicBottomBinding
import com.crow.module_book.model.entity.comic.reader.ReaderEvent.READER_AREA
import com.crow.module_book.model.entity.comic.reader.ReaderEvent.READER_MODE
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.module_book.ui.viewmodel.ComicViewModel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.slider.Slider
import com.google.android.material.slider.Slider.OnSliderTouchListener
import org.koin.androidx.viewmodel.ext.android.activityViewModel


class ComicBottomSheetFragment : BaseMviBottomSheetDialogFragment<BookFragmentComicBottomBinding>() {

    private val mComicVm by activityViewModel<ComicViewModel>()

    override fun getViewBinding(inflater: LayoutInflater) = BookFragmentComicBottomBinding.inflate(layoutInflater)

    override fun onStart() {
        super.onStart()

        dialog?.let { dialog ->
            // 配置行为
            (dialog as BottomSheetDialog).apply {
                dismissWithAnimation = true
                behavior.saveFlags = BottomSheetBehavior.SAVE_ALL
                behavior.isFitToContents = true
                behavior.halfExpandedRatio = 0.5f
                behavior.maxHeight = (resources.displayMetrics.heightPixels  * 0.8).toInt()
            }

            // 沉浸式
            dialog.window?.let { window ->
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = ColorUtils.setAlphaComponent(Color.WHITE, 1)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightNavigationBars = !MangaXThemeExt.isDarkMode()
                }
            }

            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
                alpha = 0.9f
            }
        }
    }

    override fun initObserver(saveInstanceState: Bundle?) {
        if (this == null) return
        when(ReaderSetting.mReaderMode) {
            ComicCategories.READER_MODE_STANDARD -> { mBinding.buttonStandard.isChecked = true }
            ComicCategories.READER_MODE_STRIPT -> { mBinding.buttonStript.isChecked = true }
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR -> {
                mBinding.buttonPageHorizontalLtr.isChecked = true
            }
            ComicCategories.READER_MODE_PAGE_VERTICAL_TTB -> {
                mBinding.buttonPageVerticalTtb.isChecked = true
            }
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL -> {
                mBinding.buttonPageHorizontalRtl.isChecked = true
            }
            ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> {
                mBinding.buttonPageVerticalBtt.isChecked = true
            }
            else -> {
                mBinding.buttonStandard.isChecked = true
            }
        }
        when(ReaderSetting.mReaderArea) {
            ComicCategories.CLOSE -> {
                mBinding.gestureGroup.check(mBinding.gestureClose.id)
                mBinding.gestureAnimationLayout.isGone = true
            }
            ComicCategories.AREA_ADAPTIVE -> {
                mBinding.gestureGroup.check(mBinding.gestureAdaptive.id)
                mBinding.gestureAnimationLayout.isVisible = true
            }
            ComicCategories.AREA_L_SHAPE -> {
                mBinding.gestureGroup.check(mBinding.gestureLShape.id)
                mBinding.gestureAnimationLayout.isVisible = true
            }
            ComicCategories.AREA_LEFT_RIGHT -> {
                mBinding.gestureGroup.check(mBinding.gestureLeftRight.id)
                mBinding.gestureAnimationLayout.isVisible = true
            }
        }
        when(ReaderSetting.mReaderAreaAnimation) {
            true -> mBinding.gestureAnimationGroup.check(mBinding.gestureAnimationEnable.id)
            false -> mBinding.gestureAnimationGroup.check(mBinding.gestureAnimationClose.id)
        }
       /* when(mReaderVolumnTopMode) {
            ComicCategories.CLOSE -> { mBinding.volumnTopGroup.check(R.id.volumn_close) }
            ComicCategories.LOCK_OR_UNLOCK_SCREEN -> { mBinding.volumnTopGroup.check(R.id.volumn_lock_screen) }
            ComicCategories.NEXT_PAGE -> { mBinding.volumnTopGroup.check(R.id.volumn_next_page) }
            ComicCategories.PREV_PAGE -> { mBinding.volumnTopGroup.check(R.id.volumn_prev_page) }
            ComicCategories.NEXT_CHAPTER -> { mBinding.volumnTopGroup.check(R.id.volumn_next_chapter) }
            ComicCategories.PREV_CHAPTER -> { mBinding.volumnTopGroup.check(R.id.volumn_prev_chapter) }
            ComicCategories.COMMENT_ON_OFF -> { mBinding.volumnTopGroup.check(R.id.volumn_comment) }
        }
        when(mReaderVolumnBottomMode) {
            ComicCategories.CLOSE -> { mBinding.volumnBottomGroup.check(R.id.volumn_close) }
            ComicCategories.LOCK_OR_UNLOCK_SCREEN -> { mBinding.volumnBottomGroup.check(R.id.volumn_lock_screen) }
            ComicCategories.NEXT_PAGE -> { mBinding.volumnBottomGroup.check(R.id.volumn_next_page) }
            ComicCategories.PREV_PAGE -> { mBinding.volumnBottomGroup.check(R.id.volumn_prev_page) }
            ComicCategories.NEXT_CHAPTER -> { mBinding.volumnBottomGroup.check(R.id.volumn_next_chapter) }
            ComicCategories.PREV_CHAPTER -> { mBinding.volumnBottomGroup.check(R.id.volumn_prev_chapter) }
            ComicCategories.COMMENT_ON_OFF -> { mBinding.volumnBottomGroup.check(R.id.volumn_comment) }
        }*/
        when(ReaderSetting.mReaderScrollMode) {
            ComicCategories.SCROLL_CUSTOM -> {
                mBinding.movePxSlider.isVisible = true
                mBinding.scrollGroup.check(mBinding.scrollCustom.id)
            }
            ComicCategories.SCROLL_HALF -> mBinding.scrollGroup.check(mBinding.scrollScreenHalf.id)
            ComicCategories.PAGE -> mBinding.scrollGroup.check(mBinding.scrollPage.id)
        }
        mBinding.prefetchSlider.value = ReaderSetting.mReaderPrefetchCount.toFloat()
        mBinding.movePxSlider.value = ReaderSetting.mReaderScrollValue.toFloat()
    }

    override fun initView(bundle: Bundle?) {
        mBinding.buttonPageHorizontalLtr.isSelected = true
        mBinding.movePxSlider.valueFrom = 0f
        immersionPadding(mBinding.root) { _, insets, _ -> mBinding.movePxSlider.valueTo = resources.displayMetrics.heightPixels.toFloat() + insets.top + insets.bottom }
    }

    override fun initListener() {
        mBinding.apply {

            @IdRes var checkedId = -1
            @IdRes var checkedAreaId = -1
            @IdRes var checkedAnimationId = -1
            @IdRes var checkedScrollId = -1
            @IdRes var checkedVolumnTopId = -1
            @IdRes var checkedVolumnBottomId = -1
            var isprefetchSliding = false
            val prefetchSlideListener = Slider.OnChangeListener { _, f1, _ -> ReaderSetting.saveReaderPrefetchCount(f1.toInt()) }
            var isScrollSliding = false
            val scrollSlideListener = Slider.OnChangeListener { _, f1, _ -> ReaderSetting.saveReaderScrollValue(f1.toInt()) }
            buttonToggle.addOnButtonCheckedListener { toggle, id, isChecked ->
                if(isChecked)
                    BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
                        override fun onIntervalFailure(gapTime: Long) {
                            when(checkedId) {
                                buttonStandard.id -> {
                                    buttonStandard.isChecked = true
                                }
                                buttonStript.id -> {
                                    buttonStript.isChecked = true
                                }
                                buttonPageHorizontalLtr.id -> {
                                    buttonPageHorizontalLtr.isChecked = true
                                }
                                buttonPageVerticalTtb.id -> {
                                    buttonPageVerticalTtb.isChecked = true
                                }
                                buttonPageHorizontalRtl.id -> {
                                    buttonPageHorizontalRtl.isChecked = true
                                }
                                buttonPageVerticalBtt.id -> {
                                    buttonPageVerticalBtt.isChecked = true
                                }
                            }
                        }
                        override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                            checkedId = id
                            if (isChecked) {
                                when(id) {
                                    buttonStandard.id -> {
                                        sendOptionResult(READER_MODE, ComicCategories.READER_MODE_STANDARD)
                                    }
                                    buttonStript.id -> {
                                        sendOptionResult(READER_MODE, ComicCategories.READER_MODE_STRIPT)
                                    }
                                    buttonPageHorizontalLtr.id -> {
                                        sendOptionResult(READER_MODE, ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR)
                                    }
                                    buttonPageVerticalTtb.id -> {
                                        sendOptionResult(READER_MODE, ComicCategories.READER_MODE_PAGE_VERTICAL_TTB)
                                    }
                                    buttonPageHorizontalRtl.id -> {
                                        sendOptionResult(READER_MODE, ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL)
                                    }
                                    buttonPageVerticalBtt.id -> {
                                        sendOptionResult(READER_MODE, ComicCategories.READER_MODE_PAGE_VERTICAL_BTT)
                                    }
                                }
                            }
                        }
                    })
            }
            gestureGroup.setOnCheckedStateChangeListener { chipGroup, _ ->
                val id = chipGroup.checkedChipId
                if (checkedAreaId == id) { return@setOnCheckedStateChangeListener }
                checkedAreaId = id
                when(id) {
                    gestureClose.id -> {
                        gestureAnimationLayout.setAnimationLayoutVisibility(false)
                        sendOptionResult(READER_AREA, ComicCategories.CLOSE)
                    }
                    gestureAdaptive.id -> {
                        gestureAnimationLayout.setAnimationLayoutVisibility(true)
                        sendOptionResult(READER_AREA, ComicCategories.AREA_ADAPTIVE)
                    }
                    gestureLShape.id -> {
                        gestureAnimationLayout.setAnimationLayoutVisibility(true)
                        sendOptionResult(READER_AREA, ComicCategories.AREA_L_SHAPE)
                    }
                    gestureLeftRight.id -> {
                        gestureAnimationLayout.setAnimationLayoutVisibility(true)
                        sendOptionResult(READER_AREA, ComicCategories.AREA_LEFT_RIGHT)
                    }
                }
            }
            gestureAnimationGroup.setOnCheckedStateChangeListener { chipGroup, _ ->
                val id = chipGroup.checkedChipId
                if (checkedAnimationId == id) { return@setOnCheckedStateChangeListener }
                checkedAnimationId = id
                val isEnable = when(id) {
                    mBinding.gestureAnimationClose.id -> { false }
                    mBinding.gestureAnimationEnable.id -> { true }
                    else -> return@setOnCheckedStateChangeListener
                }
                ReaderSetting.saveReaderAreaAnimation(isEnable)
            }
            scrollGroup.setOnCheckedStateChangeListener { chipGroup, _ ->
                val id = chipGroup.checkedChipId
                if (checkedScrollId == id) { return@setOnCheckedStateChangeListener }
                checkedScrollId = id
                val mode = when(id) {
                    mBinding.scrollCustom.id -> {
                        mBinding.movePxSliderFrame.setAnimationLayoutVisibility(true)
                        ComicCategories.SCROLL_CUSTOM
                    }
                    mBinding.scrollScreenHalf.id -> {
                        mBinding.movePxSliderFrame.setAnimationLayoutVisibility(false)
                        ComicCategories.SCROLL_HALF
                    }
                    mBinding.scrollPage.id -> {
                        mBinding.movePxSliderFrame.setAnimationLayoutVisibility(false)
                        ComicCategories.PAGE
                    }
                    else -> return@setOnCheckedStateChangeListener
                }
                val value = mBinding.movePxSlider.value.toInt()
                ReaderSetting.saveReaderScrollMode(mode)
                ReaderSetting.saveReaderScrollValue(value)
            }
            movePxSlider.addOnSliderTouchListener(object : OnSliderTouchListener{
                override fun onStartTrackingTouch(slider: Slider) {
                    if (!isScrollSliding) {
                        ReaderSetting.saveReaderScrollValue(slider.value.toInt())
                    }
                    isScrollSliding = true
                    slider.addOnChangeListener(scrollSlideListener)
                }
                override fun onStopTrackingTouch(slider: Slider) {
                    isScrollSliding = false
                    slider.clearOnChangeListeners()
                }
            })
            prefetchSlider.addOnSliderTouchListener(object : OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {
                    if (!isprefetchSliding) {
                        ReaderSetting.saveReaderPrefetchCount(slider.value.toInt())
                    }
                    isprefetchSliding = true
                    slider.addOnChangeListener(prefetchSlideListener)
                }
                override fun onStopTrackingTouch(slider: Slider) {
                    isprefetchSliding = false
                    slider.clearOnChangeListeners()
                }
            })
           /* volumnTopGroup.setOnCheckedStateChangeListener { chipGroup, _ ->
                val id = chipGroup.checkedChipId
                if (checkedVolumnTopId == id) { return@setOnCheckedStateChangeListener }
                checkedVolumnTopId = id
                val mode = when(id) {
                    R.id.volumn_close -> { ComicCategories.CLOSE }
                    R.id.volumn_lock_screen -> { ComicCategories.LOCK_OR_UNLOCK_SCREEN }
                    R.id.volumn_comment -> { ComicCategories.COMMENT_ON_OFF }
                    R.id.volumn_next_page -> { ComicCategories.NEXT_PAGE }
                    R.id.volumn_prev_page -> { ComicCategories.PREV_PAGE }
                    R.id.volumn_next_chapter -> { ComicCategories.NEXT_CHAPTER }
                    R.id.volumn_prev_chapter -> { ComicCategories.PREV_CHAPTER }
                    else -> return@setOnCheckedStateChangeListener
                }
                viewLifecycleOwner.lifecycleScope.launch {
                    mComicVm.updateReaderSetting { copy(mReaderVolumnTopMode = mode) }
                }
            }
            volumnBottomGroup.setOnCheckedStateChangeListener { chipGroup, _ ->
                val id = chipGroup.checkedChipId
                if (checkedVolumnBottomId == id) { return@setOnCheckedStateChangeListener }
                checkedVolumnBottomId = id
                val mode = when(id) {
                    R.id.volumn_close -> { ComicCategories.CLOSE }
                    R.id.volumn_lock_screen -> { ComicCategories.LOCK_OR_UNLOCK_SCREEN }
                    R.id.volumn_comment -> { ComicCategories.COMMENT_ON_OFF }
                    R.id.volumn_next_page -> { ComicCategories.NEXT_PAGE }
                    R.id.volumn_prev_page -> { ComicCategories.PREV_PAGE }
                    R.id.volumn_next_chapter -> { ComicCategories.NEXT_CHAPTER }
                    R.id.volumn_prev_chapter -> { ComicCategories.PREV_CHAPTER }
                    else -> return@setOnCheckedStateChangeListener
                }
                viewLifecycleOwner.lifecycleScope.launch {
                    mComicVm.updateReaderSetting { copy(mReaderVolumnBottomMode = mode) }
                }
            }*/
        }

//        hideBottomPage.doOnClickInterval { sendOptionResult(ReaderEvent.HIDE_INFOBAR_BOTTOM, hideBottomPage.isChecked) }
//        hideChapter.doOnClickInterval { sendOptionResult(ReaderEvent.HIDE_INFOBAR_CHAPTER, hideChapter.isChecked) }
//        hidePage.doOnClickInterval { sendOptionResult(ReaderEvent.HIDE_INFOBAR_PAGE, hidePage.isChecked) }
//        hidePagePercent.doOnClickInterval { sendOptionResult(ReaderEvent.HIDE_INFOBAR_PAGE_PERCENT, hidePagePercent.isChecked) }
//        hideTime.doOnClickInterval { sendOptionResult(ReaderEvent.HIDE_INFOBAR_TIME, hideTime.isChecked) }
    }

    private fun ViewGroup.setAnimationLayoutVisibility(isVisible: Boolean) {
        tag?.let { (it as ValueAnimator).cancel() }
        if (this.isVisible) {
            if (isVisible) return
        } else {
            if (!isVisible) return
        }
        val vHeightInt = if (isGone) {
            measure(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            measuredHeight
        } else {
            measuredHeight
        }
        val animationStart: Int
        val animationEnd: Int
        if (isGone) {
            animationStart = 0
            animationEnd = vHeightInt
        } else {
            animationStart = vHeightInt
            animationEnd = 0
        }
        tag = ValueAnimator.ofInt(animationStart, animationEnd).apply {
            duration = 300
            interpolator = LinearInterpolator()
            addListener(object : Animator.AnimatorListener {
                override fun onAnimationRepeat(animation: Animator) { }
                override fun onAnimationCancel(animation: Animator) {
                    this@setAnimationLayoutVisibility.isVisible = isVisible
                }
                override fun onAnimationEnd(animation: Animator) {
                    this@setAnimationLayoutVisibility.isVisible = isVisible
                }
                override fun onAnimationStart(animation: Animator) {
                    if(isGone) this@setAnimationLayoutVisibility.isVisible = true
                }
            })
            addUpdateListener {
                updateLayoutParams<LinearLayout.LayoutParams> {
                    this.height = it.animatedValue as Int
                }
            }
            start()
        }
    }

    private fun sendOptionResult(event: Int, type: Any) {
        parentFragmentManager.setFragmentResult(ComicActivity.ACTIVITY_OPTION,
            bundleOf(
                ComicActivity.EVENT to event,
                ComicActivity.VALUE to type
            )
        )
    }
}