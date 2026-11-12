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
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.androidx.compose.koinViewModel
import com.crow.mangax.R as mangaR

/**
 * 首页目的地。
 *
 * 对应原来的 [com.crow.module_home.ui.fragment.HomeFragment]：把「状态 + ViewModel 输出」
 * 从 Fragment 搬进 Compose，视图部分原样复用 [HomeScreen]。
 *
 * 与 Fragment 版的差别只有宿主形态：
 * - 生命周期作用域由 LaunchedEffect 承担（原来靠 repeatOnLifecycle）；
 * - 头像由外壳统一持有（抽屉头像与顶栏头像共用同一份账户状态），这里只接收 Drawable；
 * - 搜索改成独立目的地（施工说明第 4 步），页内搜索层不再打开，相关回调留空；
 * - 滚动位置交给 NavHost 的 SaveableStateHolder 保存（rememberScrollState 本身是 rememberSaveable），
 *   不再手写 saveScrollY / getScrollY。
 */
@Composable
fun HomeRoute(
    avatar: Drawable?,
    onOpenDrawer: () -> Unit,
    onNotice: () -> Unit,
    onOpenSearch: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onTopic: (topic: Topices) -> Unit,
) {
    val vm: HomeViewModel = koinViewModel()
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var state by remember { mutableStateOf(HomeUiState()) }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.onOutput，协程随组合树起落
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is HomeIntent.GetHomePage -> intent.mViewState
                    .doOnSuccess {
                        state = state.copy(homeRefreshing = false, contentVisible = true, errorVisible = false)
                    }
                    .doOnError { _, _ ->
                        state = state.copy(homeRefreshing = false)
                        // 有旧数据就继续显示，只在列表为空时整屏报错
                        state = if (vm.mBanners.value.isEmpty()) {
                            state.copy(contentVisible = false, errorVisible = true)
                        } else {
                            state.copy(contentVisible = true, errorVisible = false)
                        }
                    }

                // 刷新获取推荐：不启用加载动画，失败只提示
                is HomeIntent.GetRecPageByRefresh -> intent.mViewState
                    .doOnError { _, _ -> toast(context.getString(mangaR.string.mangax_loading_error)) }
                    .doOnSuccess { }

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
        BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
            override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                state = state.copy(homeRefreshing = true)
                vm.input(HomeIntent.GetHomePage())
            }

            override fun onIntervalFailure(gapTime: Long) {
                // 被间隔挡住：把指示器收回去，否则会一直转
                state = state.copy(homeRefreshing = false)
            }
        })
    }

    HomeScreen(
        state = state.copy(avatar = avatar),
        scrollState = scrollState,
        banners = vm.mBanners,
        recommend = vm.mRecommend,
        topics = vm.mTopics,
        onOpenDrawer = onOpenDrawer,
        onNotice = onNotice,
        onSearch = onOpenSearch,
        // 搜索页在施工说明第 4 步迁成独立目的地，页内搜索层的回调暂时没有入口
        onSearchBack = {},
        onQueryChange = {},
        onSearchSubmit = {},
        onSearchTabChange = {},
        onSearchRefresh = {},
        onHomeRefresh = refreshHome,
        onRetry = refreshHome,
        onBannerClick = { banner ->
            BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                    val pathword = banner.mComic?.mPathWord ?: return
                    onComicInfo(banner.mBrief, pathword)
                }

                override fun onIntervalFailure(gapTime: Long) = Unit
            })
        },
        onRecommendClick = { name, pathword -> onComicInfo(name, pathword) },
        onTopicClick = onTopic,
        onRecommendRefresh = { vm.input(HomeIntent.GetRecPageByRefresh()) },
        // 搜索层不再展开（state.searchCreated 恒为 false），这里只是满足 HomeScreen 的签名
        searchShell = {},
    )
}
