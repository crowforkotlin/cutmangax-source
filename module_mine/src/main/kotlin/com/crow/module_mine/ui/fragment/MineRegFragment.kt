package com.crow.module_mine.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.compose.RegisterScreen
import com.crow.module_mine.ui.compose.RegisterUiState
import com.crow.module_mine.ui.viewmodel.MineViewModel
import org.koin.androidx.viewmodel.ext.android.getViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 注册页（Compose 版）。
 *
 * 注册成功后按当前是否已有登录态分两路：没有就立刻用刚注册的账号密码自动登录，
 * 已有就提示成功并返回。两条路径都要保留账号密码，所以它们在字段里单独存一份。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [MineViewModel.output]。
 */
class MineRegFragment : Fragment() {

    private val mVm by viewModel<MineViewModel>()

    /** 全局账户 ViewModel：自动登录成功后写回内存，别的页面共用同一份。 */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    private var mState by mutableStateOf(RegisterUiState())

    /** 校验通过后的账号密码：自动登录要再用一次，不能从输入框现读 */
    private var mUsername = ""
    private var mPassword = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    RegisterScreen(
                        state = mState,
                        onBack = { navigateBack() },
                        onUsernameChange = { mState = mState.copy(username = it) },
                        onPasswordChange = { mState = mState.copy(password = it) },
                        onRepeatPasswordChange = { mState = mState.copy(repeatPassword = it) },
                        onRegister = { doRegister() },
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        immersionPadding(view)

        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
                    is MineIntent.Reg -> intent.mViewState
                        .doOnError { _, msg ->
                            mState = mState.copy(isLoading = false)
                            toast(msg ?: getString(mangaR.string.mangax_unknow_error))
                        }
                        .doOnSuccess {
                            if (intent.mineResultsResp != null) {
                                if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
                                    toast(getString(R.string.mine_reg_login_auto))
                                    mVm.input(MineIntent.Login(username = mUsername, password = mPassword))
                                } else {
                                    toast(getString(R.string.mine_reg_ok))
                                    navigateBack()
                                }
                            } else {
                                mState = mState.copy(isLoading = false)
                                // 服务端把错误信息放在 detail 里，带 "Error: " 前缀，展示前去掉
                                toast(intent.mineResultErrorResp?.mDetail.orEmpty().removePrefix("Error: "), false)
                            }
                        }

                    is MineIntent.Login -> intent.mViewState
                        .doOnError { _, msg ->
                            toast(msg ?: getString(mangaR.string.mangax_unknow_error))
                            navigateBack()
                        }
                        .doOnSuccess {
                            val account = intent.mineResultOkResp
                            if (account != null) {
                                mMangaXVm.updateAccount(account)
                                toast(getString(R.string.mine_login_ok))
                            } else if (intent.mineResultErrorResp != null) {
                                toast(intent.mineResultErrorResp?.mDetail.orEmpty().removePrefix("Error: "), false)
                            }
                            navigateBack()
                        }

                    else -> Unit
                }
            }
        }
    }

    private fun doRegister() {
        if (mState.isLoading) {
            toast(getString(mangaR.string.mangax_loading_now))
            return
        }
        val username = mVm.getUsername(mState.username) ?: return toast(getString(R.string.mine_usr_invalid))
        val password = mVm.getPassword(mState.password) ?: return toast(getString(R.string.mine_pwd_invalid))
        if (password != mState.repeatPassword) return toast(getString(R.string.mine_pwd_not_match))
        mUsername = username
        mPassword = password
        mState = mState.copy(isLoading = true)
        mVm.input(MineIntent.Reg(username = username, password = password))
    }
}
