package com.crow.module_mine.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.Transition
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.crow.base.application.app
import com.crow.base.tools.extensions.getNavigationBarHeight
import com.crow.base.tools.extensions.getStatusBarHeight
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.databinding.MineFragmentRegBinding
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.viewmodel.MineViewModel
import kotlinx.coroutines.delay
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/ui/fragment
 * @Time: 2023/4/8 14:35
 * @Author: CrowForKotlin
 * @Description: UserRegFragment
 * @formatter:on
 **************************/
class MineRegFragment : BaseMviFragment<MineFragmentRegBinding>() {

    /**
     * 共享用户VM
     *
     * 2023-09-07 23:19:24 周四 下午
     */
    private val mVm by viewModel<MineViewModel>()
    private val mMangaXVm by globalViewModel<MangaXViewModel>()
    private var mCurrentTime: Long = 0
    private var mUsrname: String = ""
    private var mPassword: String = ""

    /**
     * 字符串值是否相同？（用于校验密码） true 返回 this false 返回 null
     *
     * 2023-09-07 23:19:40 周四 下午
     */
    private fun String?.getIsSame(target: String) : String? = if(this == target) this else null

    /**
     * 获取ViewBinding
     *
     * 2023-09-07 23:20:33 周四 下午
     */
    override fun getViewBinding(inflater: LayoutInflater) = MineFragmentRegBinding.inflate(inflater)

    /**
     * 初始化视图
     *
     * 2023-09-07 23:20:51 周四 下午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        mBinding.root.setPadding(0, mContext.getStatusBarHeight(), 0, mContext.getNavigationBarHeight())
    }

    /**
     * 初始化监听器
     *
     * 2023-09-07 23:21:07 周四 下午
     */
    override fun initListener() {

        mBinding.topbar.navigateIconClickGap { navigateBack() }

        mBinding.reg.setClickListener {
            if (mBinding.loading.isVisible) {
                toast(getString(mangaR.string.mangax_loading_now))
                return@setClickListener
            }
            mCurrentTime = System.currentTimeMillis()
            val username = mVm.getUsername(mBinding.usrEditText.text.toString()) ?: return@setClickListener toast(getString(R.string.mine_usr_invalid))
            val password = (mVm.getPassword(mBinding.pwdEditText.text.toString()) ?: return@setClickListener toast(getString(R.string.mine_pwd_invalid)))
                .getIsSame(mBinding.rePwdEditText.text.toString()) ?: return@setClickListener toast(getString(R.string.mine_pwd_not_match))
            mUsrname = username
            mPassword = password
            TransitionManager.beginDelayedTransition(mBinding.root, TransitionSet()
                .apply {
                    setDuration(300L)
                    addTransition(Fade().addTarget(mBinding.loading))
                    addTransition(ChangeBounds())
                    addListener(object  : Transition.TransitionListener {
                        override fun onTransitionStart(transition: Transition) { }
                        override fun onTransitionCancel(transition: Transition) { }
                        override fun onTransitionPause(transition: Transition) { }
                        override fun onTransitionResume(transition: Transition) { }
                        override fun onTransitionEnd(transition: Transition) {
                            mVm.input(MineIntent.Reg(username = username, password = password))
                        }
                    })
                })
            mBinding.loading.isVisible = true

        }
    }

    /**
     * 初始化观察者
     *
     * 2023-09-07 23:21:15 周四 下午
     */
    override fun initObserver(saveInstanceState: Bundle?) {
        mVm.onOutput { intent ->
            when(intent) {
                is MineIntent.Reg -> {
                    intent.mViewState
                        .doOnError { _, msg ->
                            postResult {
                                finishTransition()
                                toast(msg ?: app.getString( com.crow.mangax.R.string.mangax_unknow_error)) }
                            }
                        .doOnSuccess {
                            postResult {
                                if (intent.mineResultsResp != null) {
                                    if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
                                        toast(getString(R.string.mine_reg_login_auto))
                                        mVm.input(MineIntent.Login(username = mUsrname, password = mPassword))
                                    } else {
                                        toast(getString(R.string.mine_reg_ok))
                                        navigateBack()
                                    }
                                } else {
                                    runCatching { intent.mineResultErrorResp?.mDetail.orEmpty().removePrefix("Error: ") }
                                        .onFailure { toast(intent.mineResultErrorResp?.mDetail.orEmpty(), false) }
                                        .onSuccess { toast(it, false) }
                                    finishTransition()
                                }
                            }
                        }
                }
                is MineIntent.Login -> {
                    intent.mViewState
                        .doOnError { _, msg ->
                            toast(msg ?: getString(mangaR.string.mangax_unknow_error))
                            navigateBack()
                         }
                        .doOnSuccess {
                            if (intent.mineResultOkResp != null) {
                                mMangaXVm.updateAccount(intent.mineResultOkResp)
                                toast(getString(R.string.mine_login_ok))
                            } else if (intent.mineResultErrorResp != null) {
                                runCatching { intent.mineResultErrorResp?.mDetail.orEmpty().removePrefix("Error: ") }
                                    .onFailure { toast(intent.mineResultErrorResp?.mDetail.orEmpty(), false) }
                                    .onSuccess { toast(it, false) }
                            }
                            navigateBack()
                        }
                }
            }
        }
    }

    private fun finishTransition() {
        TransitionManager.beginDelayedTransition(mBinding.root, TransitionSet()
            .apply {
                setDuration(300L)
                addTransition(Fade().addTarget(mBinding.loading))
                addTransition(ChangeBounds())
                addListener(object  : Transition.TransitionListener {
                    override fun onTransitionStart(transition: Transition) { }
                    override fun onTransitionCancel(transition: Transition) { }
                    override fun onTransitionPause(transition: Transition) { }
                    override fun onTransitionResume(transition: Transition) { }
                    override fun onTransitionEnd(transition: Transition) { }
                })
            })
        mBinding.loading.isGone = true
    }
    private inline fun postResult(crossinline result: () -> Unit) {
        if (System.currentTimeMillis() - mCurrentTime < 1000) {
            viewLifecycleScope {
                delay(400)
                result()
            }
        } else {
            result()
        }
    }
}