package com.crow.module_home.ui.compose

import android.graphics.drawable.Drawable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.mangax.ui.compose.animation.RetopOnRequest
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.viewmodel.HomeViewModel
import com.crow.module_home.ui.viewmodel.canLoadRecommendation
import org.koin.compose.viewmodel.koinViewModel
import com.crow.mangax.R as mangaR

/**
 * 首页目的地。
 *
 * 对应原来的 `HomeFragment`：把「状态 + ViewModel 输出」
 * 从 Fragment 搬进 Compose，视图部分原样复用 [HomeScreen]。
 *
 * 与 Fragment 版的差别只有宿主形态：
 * - 生命周期作用域由 LaunchedEffect 承担（原来靠 repeatOnLifecycle）；
 * - 头像由外壳统一持有（抽屉头像与顶栏头像共用同一份账户状态），这里只接收 Drawable；
 * - 搜索是独立目的地（[SearchRoute]），本页只保留入口跳转；
 * - 滚动位置由 rememberScrollState 自动保存恢复，不再叠加手写偏移恢复。
 */
@Composable
fun HomeRoute(
    vm: HomeViewModel = koinViewModel(),
    active: Boolean,
    avatar: Drawable?,
    onAvatarClick: () -> Unit,
    onNotice: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    /** 登录态：顶栏按它决定显示"登录"文字还是头像 */
    loggedIn: Boolean = false,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onOpenRecommend: () -> Unit,
    onTopic: (topic: Topices) -> Unit,
    retopRequest: Int = 0,
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    // 只响应当前首页的请求号，平滑回顶，不触发刷新或重搜
    RetopOnRequest(retopRequest, scrollState)
    // 首帧就按已有数据决定是否展示，重进时不会先隐藏内容
    var state by remember(vm) {
        mutableStateOf(
            HomeUiState(
                contentVisible = vm.hasHomeContent,
                errorVisible = vm.mHomeInitialFailed,
            ),
        )
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.onOutput，协程随组合树起落
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is HomeIntent.GetHomePage ->
                    intent.mViewState
                        .doOnSuccess {
                            state = state.copy(contentVisible = true, errorVisible = false)
                        }.doOnError { _, _ ->
                            // 三块任一有内容就保留原内容并短暂提示，真正无内容才整屏重试
                            if (vm.hasHomeContent) {
                                state = state.copy(contentVisible = true, errorVisible = false)
                                toast(context.getString(mangaR.string.mangax_loading_error))
                            } else if (!vm.mHomeRefreshing) {
                                state = state.copy(contentVisible = false, errorVisible = true)
                            }
                        }

                // 刷新获取推荐：不启用加载动画，失败只提示
                is HomeIntent.GetRecPageByRefresh ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            (intent.mViewState as? BaseViewState.Error)?.showOnce {
                                toast(context.getString(mangaR.string.mangax_loading_error))
                            }
                        }.doOnSuccess { }

                else -> Unit
            }
        }
    }

    // 首屏：已有数据就直接显示，否则拉一次并转圈。
    // 放在观察者注册之后，避免依赖 SharedFlow 的 replay 兜住先发后收。
    LaunchedEffect(vm) {
        if (vm.hasHomeContent) {
            state = state.copy(contentVisible = true, errorVisible = false)
        } else if (!vm.mHomeRefreshing && !vm.mHomeInitialFailed) {
            // 只有真正无数据才加载，缺少单个栏目不触发重拉
            vm.input(HomeIntent.GetHomePage())
        }
    }

    val connection by DownloadNetwork.activeConnection.collectAsState()
    // 请求期间恢复的连接也要在失败后重新判定，切页本身不会触发重试。
    LaunchedEffect(vm, active, connection, vm.hasHomeContent, vm.mHomeRefreshing, vm.mHomeInitialFailed) {
        vm.retryHomeOnConnection(active, connection)
    }

    // 下拉刷新首页；用加载态防重入，避免全局事件节流误挡或提前收起指示器
    val refreshHome: () -> Unit = {
        if (!vm.mHomeRefreshing) {
            vm.input(HomeIntent.GetHomePage())
        }
    }

    HomeScreen(
        active = active,
        recommendCanLoad = canLoadRecommendation(vm.mRecLoading, vm.mRecExhausted, vm.mRecFailed),
        state = state.copy(avatar = avatar, loggedIn = loggedIn, homeRefreshing = vm.mHomeRefreshing, recommendFailed = vm.mRecFailed),
        scrollState = scrollState,
        banners = vm.mBanners,
        recommend = vm.mRecommend,
        topics = vm.mTopics,
        onAvatarClick = onAvatarClick,
        onNotice = onNotice,
        onSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onHomeRefresh = refreshHome,
        onRetry = refreshHome,
        onBannerClick = { banner ->
            BaseEvent.getSIngleInstance().interval(
                object : BaseIEventIntervalExt<BaseEvent> {
                    override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                        val pathword = banner.mComic?.mPathWord ?: return
                        onComicInfo(banner.mBrief, pathword)
                    }

                    override fun onIntervalFailure(gapTime: Long) = Unit
                },
            )
        },
        onRecommendClick = { name, pathword -> onComicInfo(name, pathword) },
        onTopicClick = onTopic,
        onRecommendRefresh = { vm.input(HomeIntent.GetRecPageByRefresh()) },
        onRecommendRetry = { vm.retryRecommendation() },
        // 推荐改成横向滚动 + 触底预取：点「更多」进推荐列表页
        onOpenRecommend = onOpenRecommend,
    )
}
