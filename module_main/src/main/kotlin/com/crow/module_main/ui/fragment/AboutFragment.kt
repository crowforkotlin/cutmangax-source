package com.crow.module_main.ui.fragment

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.Slide
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.animation.BounceInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.isVisible
import coil3.imageLoader
import coil3.load
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.getCurrentVersionName
import com.crow.base.tools.extensions.getNavigationBarHeight
import com.crow.base.tools.extensions.getStatusBarHeight
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.module_main.R
import com.crow.module_main.databinding.MainFragmentAboutBinding
import com.google.android.material.divider.MaterialDivider
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.crow.mangax.R as mangaR
import com.crow.base.R as baseR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/ui/fragment
 * @Time: 2023/4/7 13:13
 * @Author: CrowForKotlin
 * @Description: AboutAuthor
 * @formatter:on
 **************************/
class AboutFragment : BaseMviFragment<MainFragmentAboutBinding>() {

    private var mCount = 0
    private var mJob: Job? = null
    private var mIconAnimator: ObjectAnimator? = null
    private var mNinaAnimator: ObjectAnimator? = null

    override fun getViewBinding(inflater: LayoutInflater) = MainFragmentAboutBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        /*mBinding.composeView.setContent {
            MangaXTheme {
                AboutScreen()
            }
        }*/
        if (resources.displayMetrics.widthPixels > 1220) {
            (mBinding.image.layoutParams as FrameLayout.LayoutParams).apply {
                width = 1220
            }
        }

        mBinding.ctl.setPadding(0, mContext.getStatusBarHeight(), 0, mContext.getNavigationBarHeight())

        viewLifecycleScope {

            mBinding.image.load(R.drawable.main_nina2_394x907)
            mBinding.icon.load(mangaR.drawable.base_icon_app)

            mNinaAnimator = ObjectAnimator.ofFloat(mBinding.image, "translationY", 0f, 100f)
                .apply {
                    interpolator = BounceInterpolator()
                    duration = 1000
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    start()
                }

            mIconAnimator = ObjectAnimator.ofFloat(mBinding.icon, "rotation", 0f, 359f)
                .apply {
                interpolator = LinearInterpolator()
                duration = 10000
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                start()
            }
        }

        val builder = SpannableStringBuilder()

        // 电子邮箱：unknownrealize@proton.me
        builder.appendLine("4qaBIOeUteWtkOmCrueuse+8mnVua25vd25yZWFsaXplQHByb3Rvbi5tZQ==".base64DecodeToString())
        builder.appendLine()

        // 如有Bug请电邮联系，感谢各位以来的长期支持！
        builder.appendLine("4qaBIOWmguaciUJ1Z+ivt+eUtemCruiBlOezu++8jOaEn+iwouWQhOS9jeS7peadpeeahOmVv+acn+aUr+aMge+8gQ".base64DecodeToString())
        builder.appendLine()

        // cutmangax是三方拷贝漫画、热辣漫画阅读及番剧预览的客户端，数据均来自网络！
        builder.appendLine("4qaBIGN1dG1hbmdheOaYr+S4ieaWueaLt+i0nea8q+eUu+OAgeeDrei+o+a8q+eUu+mYheivu+WPiueVquWJp+mihOiniOeahOWuouaIt+err++8jOaVsOaNruWdh+adpeiHque9kee7nO+8gQ==".base64DecodeToString())

        mBinding.content.text = builder
        mBinding.version.text = getString(R.string.main_about_app_version, getCurrentVersionName().split("_")[0])
    }

    override fun initListener() {
        mBinding.topbar.navigateIconClickGap { navigateBack() }
        mBinding.icon.setOnClickListener { /*clickIcon()*/ }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mNinaAnimator?.cancel()
        mNinaAnimator = null
        mIconAnimator?.cancel()
        mIconAnimator = null
        mCount = 0
        mJob?.cancel()
        mJob = null
    }

    private fun clickIcon() {
        if (mCount <= 5) {
            mJob?.cancel()
            mJob = viewLifecycleScope {
                delay(200)
                mCount = 0
            }
        } else {
            return
        }
        mCount ++
        if (mCount == 5) {
            mJob?.cancel()
            mCount = 6
            createView()
            toast("Ciallo～(∠・ω< )⌒☆")
        }
    }

    private fun createView() {
        val devDividerTop = MaterialDivider(mContext).apply {
            id = R.id.diver_dev_top
            layoutParams = ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
                topToTop = R.id.switch_dev
                startToStart = R.id.switch_dev
                endToEnd = R.id.switch_dev
            }
        }

        val switchDev = MaterialSwitch(mContext).apply {
            id = R.id.switch_dev
            val dp10 = mContext.resources.getDimensionPixelOffset(baseR.dimen.base_dp10)
            setPadding(dp10, dp10, dp10, dp10)
            text = context.getString(R.string.main_developer_mode)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(baseR.dimen.base_sp12_5))
            setTypeface(null, Typeface.BOLD)
            isChecked = MangaXPreferencesConfig.mDeveloperModeEnable
            layoutParams = ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
                topToBottom = R.id.cardview
                startToStart = R.id.cardview
                endToEnd = R.id.cardview
                topMargin = resources.getDimensionPixelSize(baseR.dimen.base_dp10)
            }
        }
        switchDev.setOnCheckedChangeListener { _, isChecked ->
            MangaXPreferencesConfig.saveDeveloperMode(isChecked)
            if (isChecked) {
                toast("Success!")
            }
        }

        val devDividerBottom = MaterialDivider(mContext).apply {
            id = View.generateViewId()
            layoutParams = ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
                topToBottom = switchDev.id
                startToStart = switchDev.id
                endToEnd = switchDev.id
            }
        }

        val transition = TransitionSet()
            .setDuration(BASE_ANIM_300L)
            .addTransition(Fade().addTarget(switchDev).addTarget(devDividerBottom).addTarget(devDividerTop))
            .addTransition(ChangeBounds())
        TransitionManager.beginDelayedTransition(mBinding.root, transition)

        mBinding.ctl.addView(devDividerTop)
        mBinding.ctl.addView(switchDev)
        mBinding.ctl.addView(devDividerBottom)

        val constraintSet = ConstraintSet()
        constraintSet.clone(mBinding.ctl)
        constraintSet.applyTo(mBinding.ctl)
    }
}
