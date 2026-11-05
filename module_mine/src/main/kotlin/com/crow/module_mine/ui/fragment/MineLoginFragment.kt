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
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.getNavigationBarHeight
import com.crow.base.tools.extensions.getStatusBarHeight
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.databinding.MineFragmentLoginBinding
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.viewmodel.MineViewModel
import kotlinx.coroutines.delay
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR


class MineLoginFragment : BaseMviFragment<MineFragmentLoginBinding>(){


    /** （Activity 级别） 用户VM */
    private val mVm by viewModel<MineViewModel>()
    private val mMangaXVm by globalViewModel<MangaXViewModel>()
    private var mCurrentTime: Long = 0

    /** 获取ViewBinding */
    override fun getViewBinding(inflater: LayoutInflater) = MineFragmentLoginBinding.inflate(inflater)

    /** 初始化观察者 */
    override fun initObserver(saveInstanceState: Bundle?) {
        mVm.onOutput { intent ->
            when (intent) {

                // loading(加载动画) -> error(失败) 或 result(成功) -> success(取消动画)
                is MineIntent.Login -> {
                    intent.mViewState
                        .doOnError { _, msg ->
                            postResult {
                                finishTransition()
                                toast(msg ?: getString(mangaR.string.mangax_unknow_error))
                            }
                        }
                        .doOnSuccess {
                            postResult {
                                if (intent.mineResultOkResp != null) {
                                    mMangaXVm.updateAccount(intent.mineResultOkResp)
                                    toast(getString(R.string.mine_login_ok))
                                    navigateBack()
                                } else {
                                    finishTransition()
                                    runCatching { intent.mineResultErrorResp?.mDetail.orEmpty().removePrefix("Error: ") }
                                        .onFailure { toast(intent.mineResultErrorResp?.mDetail.orEmpty(), false) }
                                        .onSuccess { toast(it, false) }
                                }
                            }
                        }
                }

                else -> { }
            }
        }
    }

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        mBinding.root.setPadding(0, mContext.getStatusBarHeight(), 0, mContext.getNavigationBarHeight())

    }

    /** 初始化监听器 */
    override fun initListener() {

        mBinding.topbar.navigateIconClickGap { navigateBack() }

        mBinding.login.setClickListener {
            if (mBinding.loading.isVisible) {
                toast(getString(mangaR.string.mangax_loading_now))
                return@setClickListener
            }
            val username = mVm.getUsername(mBinding.usrEditText.text.toString()) ?: return@setClickListener toast(getString(R.string.mine_usr_invalid))
            val password = mVm.getPassword(mBinding.pwdEditText.text.toString()) ?: return@setClickListener toast(getString(R.string.mine_pwd_invalid))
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
                            mVm.input(MineIntent.Login(username = username, password = password))
                        }
                    })
                })
            mBinding.loading.isVisible = true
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