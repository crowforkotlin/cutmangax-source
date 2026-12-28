package com.crow.module_home.ui.compose

import android.graphics.drawable.Drawable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.crow.mangax.ui.compose.animation.RetopOnRequest
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.viewmodel.HomeViewModel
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
    var state by remember { mutableStateOf(HomeUiState()) }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.onOutput，协程随组合树起落
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is HomeIntent.GetHomePage ->
                    intent.mViewState
                        .doOnSuccess {
                            state = state.copy(homeRefreshing = false, contentVisible = true, errorVisible = false)
                        }.doOnError { _, _ ->
                            state = state.copy(homeRefreshing = false)
                            // 有旧数据就继续显示，只在列表为空时整屏报错
                            state =
                                if (vm.mBanners.value.isEmpty()) {
                                    state.copy(contentVisible = false, errorVisible = true)
                                } else {
                                    state.copy(contentVisible = true, errorVisible = false)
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
        if (vm.mBanners.value.isEmpty() || vm.mRecommend.value.isEmpty()) {
            state = state.copy(homeRefreshing = true)
            vm.input(HomeIntent.GetHomePage())
        } else {
            state = state.copy(contentVisible = true)
        }
    }

    // 下拉刷新首页；连点由 BaseEvent 的间隔挡住
    val refreshHome: () -> Unit = {
        BaseEvent.getSIngleInstance().interval(
            object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                    state = state.copy(homeRefreshing = true)
                    vm.input(HomeIntent.GetHomePage())
                }

                override fun onIntervalFailure(gapTime: Long) {
                    // 被间隔挡住：把指示器收回去，否则会一直转
                    state = state.copy(homeRefreshing = false)
                }
            },
        )
    }

    HomeScreen(
        state = state.copy(avatar = avatar, loggedIn = loggedIn),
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
        // 推荐改成横向滚动 + 触底预取：点「更多」进推荐列表页
        onOpenRecommend = onOpenRecommend,
    )
}
