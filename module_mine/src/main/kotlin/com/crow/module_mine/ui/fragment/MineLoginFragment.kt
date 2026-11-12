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
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.compose.LoginScreen
import com.crow.module_mine.ui.compose.LoginUiState
import com.crow.module_mine.ui.viewmodel.MineViewModel
import org.koin.androidx.viewmodel.ext.android.getViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 登录页（Compose 版）。
 *
 * 校验规则与登录请求仍在 ViewModel 里，这里只做三件事：把输入放进 [LoginUiState]、
 * 把登录动作发出去、把成功/失败翻译成提示与返回。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [MineViewModel.output]。
 */
class MineLoginFragment : Fragment() {

    private val mVm by viewModel<MineViewModel>()

    /** 全局账户 ViewModel：登录成功后写回内存，别的页面共用同一份。 */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    private var mState by mutableStateOf(LoginUiState())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    LoginScreen(
                        state = mState,
                        onBack = { navigateBack() },
                        onUsernameChange = { mState = mState.copy(username = it) },
                        onPasswordChange = { mState = mState.copy(password = it) },
                        onLogin = { doLogin() },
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
                if (intent !is MineIntent.Login) return@output
                intent.mViewState
                    .doOnError { _, msg ->
                        mState = mState.copy(isLoading = false)
                        toast(msg ?: getString(mangaR.string.mangax_unknow_error))
                    }
                    .doOnSuccess {
                        val account = intent.mineResultOkResp
                        if (account != null) {
                            mMangaXVm.updateAccount(account)
                            toast(getString(R.string.mine_login_ok))
                            navigateBack()
                        } else {
                            mState = mState.copy(isLoading = false)
                            // 服务端把错误信息放在 detail 里，带 "Error: " 前缀，展示前去掉
                            toast(intent.mineResultErrorResp?.mDetail.orEmpty().removePrefix("Error: "), false)
                        }
                    }
            }
        }
    }

    private fun doLogin() {
        if (mState.isLoading) {
            toast(getString(mangaR.string.mangax_loading_now))
            return
        }
        val username = mVm.getUsername(mState.username) ?: return toast(getString(R.string.mine_usr_invalid))
        val password = mVm.getPassword(mState.password) ?: return toast(getString(R.string.mine_pwd_invalid))
        mState = mState.copy(isLoading = true)
        mVm.input(MineIntent.Login(username = username, password = password))
    }
}
