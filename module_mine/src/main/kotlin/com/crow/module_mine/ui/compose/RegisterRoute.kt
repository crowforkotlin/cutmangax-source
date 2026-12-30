@file:Suppress("FunctionName")

package com.crow.module_mine.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.viewmodel.MineViewModel
import org.koin.compose.viewmodel.koinViewModel
import com.crow.mangax.R as mangaR

/**
 * 注册页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：登录 / 注册 / 我的三个 Route 同处
 * `com.crow.module_mine.ui.compose` 包，各需要一个 `BASE`，而 Kotlin 不允许
 * 同一包里出现多个同名顶层 `const val`。外部接线写法：[RegisterRouteSpec.BASE]。
 *
 * 页面没有参数，所以只需要 BASE，不需要带 `{占位}` 段的 PATTERN。
 */
object RegisterRouteSpec {
    const val BASE = "register"
}

/**
 * 注册页的 Compose Route。
 *
 * 对应旧的 MineRegFragment：校验与注册请求仍在 [MineViewModel] 里。
 * 注册成功后按当前是否已有登录态分两路 —— 没有就立刻用刚注册的账号密码自动登录，
 * 已有就提示成功并返回。这两条路径都要再用一次账号密码，所以它们单独存一份状态，
 * 不能从输入框现读（自动登录期间输入框仍可编辑）。
 *
 * 全局账户取 [BaseViewModelStore] 上那一份，与 MainActivity / AppRoot 共用同一实例。
 *
 * 不套 MangaXTheme：外壳 MainActivity 已把整个 AppRoot 包在 MangaXTheme 里。
 *
 * @param onBack 返回上一页（注册成功且已是登录态、自动登录结束后返回）
 * @param onLogin 跳登录页（[LoginRouteSpec.BASE]）
 */
@Composable
fun RegisterRoute(
    onBack: () -> Unit,
    onLogin: () -> Unit,
) {
    val context = LocalContext.current
    val vm: MineViewModel = koinViewModel()
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)

    var state by remember { mutableStateOf(RegisterUiState()) }

    /** 校验通过后的账号密码：自动登录要再用一次，不能从输入框现读 */
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var regPending by remember { mutableStateOf(false) }
    var loginPending by remember { mutableStateOf(false) }

    fun doRegister() {
        if (state.isLoading) {
            toast(context.getString(mangaR.string.mangax_loading_now))
            return
        }
        // 校验规则仍在 ViewModel：长度 ≥ 6 且不含空格
        val checkedUsername = vm.getUsername(state.username) ?: return toast(context.getString(R.string.mine_usr_invalid))
        val checkedPassword = vm.getPassword(state.password) ?: return toast(context.getString(R.string.mine_pwd_invalid))
        if (checkedPassword != state.repeatPassword) return toast(context.getString(R.string.mine_pwd_not_match))
        username = checkedUsername
        password = checkedPassword
        regPending = true
        state = state.copy(isLoading = true)
        vm.input(MineIntent.Reg(username = checkedUsername, password = checkedPassword))
    }

    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is MineIntent.Reg ->
                    intent.mViewState
                        .doOnError { _, msg ->
                            if (!regPending) return@doOnError
                            regPending = false
                            state = state.copy(isLoading = false)
                            toast(msg ?: context.getString(mangaR.string.mangax_unknow_error))
                        }.doOnSuccess {
                            if (!regPending) return@doOnSuccess
                            regPending = false
                            if (intent.mineResultsResp != null) {
                                if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
                                    successFeedback(context.getString(R.string.mine_reg_login_auto))
                                    // 注册响应里没有 token，必须拿刚校验过的账号密码再发一次登录；
                                    // 这里刻意不关掉 isLoading：进度条一直转到自动登录出结果
                                    loginPending = true
                                    vm.input(MineIntent.Login(username = username, password = password))
                                } else {
                                    successFeedback(context.getString(R.string.mine_reg_ok))
                                    onBack()
                                }
                            } else {
                                state = state.copy(isLoading = false)
                                // 服务端把错误信息放在 detail 里，带 "Error: " 前缀，展示前去掉
                                toast(
                                    intent.mineResultErrorResp
                                        ?.mDetail
                                        .orEmpty()
                                        .removePrefix("Error: "),
                                    false,
                                )
                            }
                        }

                is MineIntent.Login ->
                    intent.mViewState
                        .doOnError { _, msg ->
                            // 自动登录失败：旧实现提示后直接返回，让用户自己再登一次
                            if (!loginPending) return@doOnError
                            loginPending = false
                            toast(msg ?: context.getString(mangaR.string.mangax_unknow_error))
                            onBack()
                        }.doOnSuccess {
                            if (!loginPending) return@doOnSuccess
                            loginPending = false
                            val account = intent.mineResultOkResp
                            if (account != null) {
                                globalVm.updateAccount(account)
                                successFeedback(context.getString(R.string.mine_login_ok))
                            } else if (intent.mineResultErrorResp != null) {
                                toast(
                                    intent.mineResultErrorResp
                                        ?.mDetail
                                        .orEmpty()
                                        .removePrefix("Error: "),
                                    false,
                                )
                            }
                            // 与旧实现一致：无论自动登录成败都退出注册页
                            onBack()
                        }

                else -> Unit
            }
        }
    }

    RegisterScreen(
        state = state,
        onBack = onBack,
        onUsernameChange = { state = state.copy(username = it) },
        onPasswordChange = { state = state.copy(password = it) },
        onRepeatPasswordChange = { state = state.copy(repeatPassword = it) },
        onRegister = { doRegister() },
        onLogin = onLogin,
    )
}
