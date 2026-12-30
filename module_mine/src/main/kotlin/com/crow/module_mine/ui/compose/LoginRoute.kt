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
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.viewmodel.MineViewModel
import org.koin.compose.viewmodel.koinViewModel
import com.crow.mangax.R as mangaR

/**
 * 登录页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：登录 / 注册 / 我的三个 Route 同处
 * `com.crow.module_mine.ui.compose` 包，各需要一个 `BASE`，而 Kotlin 不允许
 * 同一包里出现多个同名顶层 `const val`。外部接线写法：[LoginRouteSpec.BASE]。
 *
 * 页面没有参数，所以只需要 BASE，不需要带 `{占位}` 段的 PATTERN。
 */
object LoginRouteSpec {
    const val BASE = "login"
}

/**
 * 登录页的 Compose Route。
 *
 * 对应旧的 MineLoginFragment：校验规则与登录请求仍在 [MineViewModel] 里，
 * 这里只把输入放进 [LoginUiState]、把登录动作发出去、把成功 / 失败翻译成提示与返回。
 *
 * 登录成功只做三件事：写回全局账户、提示、返回。旧 Fragment 也是这三步 ——
 * 发全局事件、刷新书架这类动作并不由登录页发起（书架 / 历史各自读
 * `MangaXPreferencesConfig.mCopyToken` 与全局账户自行刷新），所以这里没有额外事件。
 *
 * 全局账户一定取 [BaseViewModelStore] 上那一份：MainActivity 与 AppRoot 用的都是它，
 * 换成默认 store 会拿到另一个实例，界面头像与登录态不会变。
 *
 * 不套 MangaXTheme：外壳 MainActivity 已把整个 AppRoot 包在 MangaXTheme 里。
 *
 * @param onBack 返回上一页（登录成功、用户点返回键都走这里）
 * @param onRegistered 跳注册页（[RegisterRouteSpec.BASE]）
 */
@Composable
fun LoginRoute(
    onBack: () -> Unit,
    onRegistered: () -> Unit,
) {
    val context = LocalContext.current
    val vm: MineViewModel = koinViewModel()
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)

    // 输入值放 Route 层而不是 Screen 内部：请求回来时整棵 Screen 会重组，
    // 登录失败后要保留用户已经输入的内容
    var state by remember { mutableStateOf(LoginUiState()) }

    // 本次登录请求是否还欠一次结果处理。
    var loginPending by remember { mutableStateOf(false) }

    fun doLogin() {
        if (state.isLoading) {
            toast(context.getString(mangaR.string.mangax_loading_now))
            return
        }
        // 校验规则仍在 ViewModel：长度 ≥ 6 且不含空格
        val username = vm.getUsername(state.username) ?: return toast(context.getString(R.string.mine_usr_invalid))
        val password = vm.getPassword(state.password) ?: return toast(context.getString(R.string.mine_pwd_invalid))
        loginPending = true
        state = state.copy(isLoading = true)
        vm.input(MineIntent.Login(username = username, password = password))
    }

    LaunchedEffect(vm) {
        vm.output { intent ->
            // 账号信息回包（登录成功后补拉的那次）：仓库已把带头像的账号写进数据库，
            // 这里重新读一次，顶栏头像就能立刻显示，不必再进「个人信息」页
            if (intent is MineIntent.GetAccountUpdateInfo) {
                intent.mViewState.doOnSuccess { globalVm.reloadAccount() }
                return@output
            }
            if (intent !is MineIntent.Login) return@output
            intent.mViewState
                .doOnError { _, msg ->
                    if (!loginPending) return@doOnError
                    loginPending = false
                    state = state.copy(isLoading = false)
                    toast(msg ?: context.getString(mangaR.string.mangax_unknow_error))
                }.doOnSuccess {
                    if (!loginPending) return@doOnSuccess
                    loginPending = false
                    val account = intent.mineResultOkResp
                    if (account != null) {
                        // updateAccount 同时写内存 StateFlow、token 与账号名偏好，
                        // 别的页面（抽屉、书架、历史）读的都是这一份
                        globalVm.updateAccount(account)
                        // 登录回包里的账号可能没有头像地址，补拉一次账号信息（与「个人信息」页同一个请求）,
                        // 否则顶栏要等用户进过个人信息页才显示头像
                        vm.input(MineIntent.GetAccountUpdateInfo())
                        successFeedback(context.getString(R.string.mine_login_ok))
                        onBack()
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
        }
    }

    LoginScreen(
        state = state,
        onBack = onBack,
        onUsernameChange = { state = state.copy(username = it) },
        onPasswordChange = { state = state.copy(password = it) },
        onLogin = { doLogin() },
        onRegister = onRegistered,
    )
}
