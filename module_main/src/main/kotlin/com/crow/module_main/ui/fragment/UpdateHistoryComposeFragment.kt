package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.BASE_ANIM_200L
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.compose.update.UpdateHistoryScreen
import com.crow.module_main.ui.compose.update.UpdateHistoryUiState
import com.crow.module_main.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * 版本历史（Compose 版）。
 *
 * 只做三件事：把 MVI 意图流翻译成 [UpdateHistoryUiState]、把下拉刷新发回 ViewModel、
 * 把返回交给导航；渲染全在 [UpdateHistoryScreen]。
 *
 * 这里没有继承 BaseMviFragment：那个基类要求子类提供 ViewBinding，而本页根视图是
 * ComposeView。它的 onOutput 只是把 ViewModel 的意图流接到生命周期上，
 * 这里用同样的 [repeatOnLifecycle] + [MainViewModel.output] 组合替代。
 */
class UpdateHistoryComposeFragment : Fragment() {

    private val mVm by viewModel<MainViewModel>()

    /** 初值即「加载中」：首帧不该先闪一下空列表再出现转圈。 */
    private var mState by mutableStateOf(UpdateHistoryUiState(isLoading = true))

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    UpdateHistoryScreen(
                        state = mState,
                        onBack = { navigateBack() },
                        onRefresh = { requestChangelog(isRefresh = true) },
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
                if (intent !is AppIntent.GetChangelog) return@output
                intent.mViewState
                    .doOnLoading { mState = mState.copy(isLoading = true) }
                    .doOnError { _, _ ->
                        mState = mState.copy(isLoading = false, isRefreshing = false, isError = true)
                    }
                    .doOnSuccess {
                        mState = mState.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = false,
                            releases = intent.resp?.releases.orEmpty(),
                        )
                    }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            // 转场动画期间不发请求：旧实现同样延迟 400ms，
            // 否则回包和进入动画撞在一起，列表会跳一下。
            delay(BASE_ANIM_200L shl 1)
            requestChangelog()
        }
    }

    private fun requestChangelog(isRefresh: Boolean = false) {
        mState = mState.copy(
            isLoading = !isRefresh,
            isRefreshing = isRefresh,
            // 重新请求前先撤掉上一次的错误提示，否则失败提示会一直压在列表上
            isError = false,
        )
        mVm.input(AppIntent.GetChangelog())
    }
}
