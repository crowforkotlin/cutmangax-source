@file:Suppress("FunctionName")

package com.crow.module_main.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.crow.base.tools.extensions.BASE_ANIM_200L
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.compose.update.UpdateHistoryScreen
import com.crow.module_main.ui.compose.update.UpdateHistoryUiState
import com.crow.module_main.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel

/**
 * 版本历史页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：本包还有关于 / 样式两个 Route 各需要一个 `BASE`，
 * Kotlin 不允许同一包里出现多个同名顶层 `const val`。
 */
object UpdateHistoryRouteNav {
    const val BASE = "settings/update"
}

/**
 * 版本历史页的 Compose Route。
 *
 * 对应旧的 UpdateHistoryComposeFragment：把 MVI 意图流翻译成 [UpdateHistoryUiState]，
 * 下拉刷新再发回 ViewModel，渲染全在 [UpdateHistoryScreen]。
 *
 * 生命周期作用域由 [LaunchedEffect] 承担（原来靠 repeatOnLifecycle + viewLifecycleScope）：
 * 目的地在返回栈里被移除时组合随之销毁，收集自然结束。
 *
 * 数据是签名过的 `changelog.json`，列表顺序即发布顺序，这里不做二次排序。
 */
@Composable
fun UpdateHistoryRoute(onBack: () -> Unit) {
    val vm: MainViewModel = koinViewModel()

    // 初值即「加载中」：首帧不该先闪一下空列表再出现转圈
    var state by remember { mutableStateOf(UpdateHistoryUiState(isLoading = true)) }

    fun requestChangelog(isRefresh: Boolean = false) {
        state =
            state.copy(
                isLoading = !isRefresh,
                isRefreshing = isRefresh,
                // 重新请求前先撤掉上一次的错误提示，否则失败提示会一直压在列表上
                isError = false,
            )
        vm.input(AppIntent.GetChangelog())
    }

    // 意图输出分发（对应旧 Fragment initObserver 里的 mVm.output）
    LaunchedEffect(vm) {
        vm.output { intent ->
            if (intent !is AppIntent.GetChangelog) return@output
            intent.mViewState
                .doOnLoading { state = state.copy(isLoading = true) }
                .doOnError { _, _ ->
                    state = state.copy(isLoading = false, isRefreshing = false, isError = true)
                }.doOnSuccess {
                    state =
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = false,
                            releases = intent.resp?.releases.orEmpty(),
                        )
                }
        }
    }

    LaunchedEffect(Unit) {
        // 转场动画期间不发请求：旧实现同样延迟 400ms，
        // 否则回包和进入动画撞在一起，列表会跳一下
        delay(BASE_ANIM_200L shl 1)
        requestChangelog()
    }

    UpdateHistoryScreen(
        state = state,
        onBack = onBack,
        onRefresh = { requestChangelog(isRefresh = true) },
    )
}
