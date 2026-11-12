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
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.toJson
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.compose.AccountScreen
import com.crow.module_mine.ui.compose.AccountUiState
import com.crow.module_mine.ui.viewmodel.MineViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.getViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 个人信息页（Compose 版）。
 *
 * 只做三件事：把本地账户与接口结果翻译成 [AccountUiState]、把刷新/退出动作发回
 * ViewModel、把头像点击交给导航。渲染全在 [AccountScreen]。
 *
 * 页面没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [MineViewModel.output]。
 */
class MineUpdateInfoFragment : Fragment() {

    private val mMineVm by viewModel<MineViewModel>()

    /**
     * 全局账户 ViewModel。
     *
     * 本页没有继承 BaseFragmentImpl，用不了它的 globalViewModel() 扩展，
     * 这里按同样的方式取同一个全局 ViewModelStore 里的实例，保证和别的页面共享同一份账户状态。
     */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    /** 初值就是「刷新中」：首帧不该先闪一下空字段再出现转圈。 */
    private var mState by mutableStateOf(AccountUiState(isRefreshing = true))

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    AccountScreen(
                        state = mState,
                        onBack = { navigateBack() },
                        onRefresh = { requestAccount() },
                        onAvatarClick = { findNavController().navigate("IconFragment", buildDefaultNavOption()) },
                        onExit = { exitAccount() },
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        immersionPadding(view)

        // 本地账户：登录、改头像后由 MangaXViewModel 推送，页面跟着更新
        repeatOnLifecycle {
            mMangaXVm.mAccount.collectLatest { account ->
                mState = mState.copy(
                    icon = account?.mIcon,
                    username = account?.mUsername.orEmpty(),
                    nickname = account?.mNickname.orEmpty(),
                    gender = account?.mGender.orEmpty(),
                    createdDate = account?.mCreateDate?.let { mMineVm.getDate(it) }.orEmpty(),
                )
            }
        }

        repeatOnLifecycle {
            mMineVm.output { intent ->
                if (intent !is MineIntent.GetAccountUpdateInfo) return@output
                intent.mViewState
                    .doOnLoading { mState = mState.copy(isRefreshing = true) }
                    .doOnError { code, msg ->
                        mState = mState.copy(isRefreshing = false)
                        // 身份过期时给用户两个都通向"退出登录"的入口，与旧实现一致
                        view.processTokenError(
                            code = code,
                            msg = msg,
                            onCancel = { exitAccount() },
                            onConfirm = { exitAccount() },
                        )
                    }
                    .doOnSuccess {
                        mState = mState.copy(isRefreshing = false)
                        val info = intent.resp?.mInfo
                        if (info == null) {
                            toast(getString(mangaR.string.mangax_unknow_error))
                        } else {
                            mState = mState.copy(
                                username = info.mUsername.orEmpty(),
                                nickname = info.mNickname,
                                gender = info.mGender?.mDisplay.orEmpty(),
                            )
                            // 数据库已在数据层更新；同步内存与 DataStore，页面内与重启后都能拿到新头像
                            syncAccountToMemory()
                        }
                    }
            }
        }

        requestAccount()
    }

    private fun requestAccount() {
        mState = mState.copy(isRefreshing = true)
        mMineVm.input(MineIntent.GetAccountUpdateInfo())
    }

    private fun exitAccount() {
        viewLifecycleOwner.lifecycleScope.launch {
            mMangaXVm.clearAccountCacheData()
            toast(getString(R.string.mine_exit_success))
            navigateBack()
        }
    }

    /**
     * 把数据库里的最新账号同步到内存状态与 DataStore。
     *
     * MangaXViewModel.mAccount 是 StateFlow，界面靠它渲染头像与昵称；
     * DataStore 决定下次启动读到的值。两处都要更新，否则页面内与重启后表现不一致。
     */
    private fun syncAccountToMemory() {
        viewLifecycleOwner.lifecycleScope.launch {
            val account = withContext(Dispatchers.IO) {
                MangaXPreferencesConfig.mCopyName.takeIf { it.isNotEmpty() }?.let {
                    appMangaXDatabase.mMineDao.findAccount(it)
                }
            } ?: return@launch
            mMangaXVm.updateAccount(account)
            withContext(Dispatchers.IO) {
                DataStoreAgent.DATA_USER.asyncEncode(toJson(account))
            }
        }
    }
}
