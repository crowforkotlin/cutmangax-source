package com.crow.module_home.ui.compose

import android.net.Uri
import androidx.annotation.DimenRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_home.model.intent.TopicIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.topic.TopicResult
import com.crow.module_home.ui.viewmodel.TopicViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 专题页的路由前缀。拼真值导航用 [BASE]，建图用 [PATTERN]。
 *
 * 两者必须分开：Navigation 建图时要求路径里的 `{占位}` 段原样保留，
 * 直接把带真值的 route 交给 composable() 会因为找不到占位而建图失败。
 */
const val BASE = "topic"

/** 建图用 pattern。[ARG_TOPIC] 段里是一段 URL 编码后的专题 JSON。 */
const val PATTERN = "topic/{topic}"

/** 专题参数在路由里的名字，AppRoot 建图时要用它声明 navArgument。 */
const val ARG_TOPIC = "topic"

/**
 * 拼出专题页的去向。
 *
 * 专题页的标题、期号与日期都取自列表项本身（[TopicScreen] 第一帧就要显示它们），
 * 而详情接口只返回简介，所以整条 [Topices] 必须随路由带过去；
 * 序列化成 JSON 再整体编码，比拆成四五个路径段更不容易在改字段时漏改。
 */
fun build(topic: Topices): String = "$BASE/${Uri.encode(toJson(topic))}"

/** 刷新兜底时长：回包一直不来时也要把头部收回去，否则下拉指示器会一直转。 */
private const val REFRESH_TIMEOUT_MS = 6000L

/**
 * 首屏转圈的兜底时长：专题接口经常比正文慢，不能让页面一直转。
 */
private const val FIRST_LOAD_TIMEOUT_MS = 3_000L

/**
 * 列表宿主回填给 Route 的刷新入口。
 *
 * 分页源只有 Composable 能收集（`collectAsLazyPagingItems`），
 * 但下拉刷新的触发点要留在 Route。用普通字段而不是 Compose 状态：
 * 这个值不参与绘制，写它不该引起重组。
 */
private class TopicPagerHost {
    var refresh: (() -> Unit)? = null
}

/**
 * 专题页目的地。
 *
 * 对应原来的 [com.crow.module_home.ui.fragment.TopicFragment]：页面状态与 ViewModel 输出
 * 从 Fragment 搬到这里，渲染仍由 [TopicScreen] 负责，分页列表的宿主也一并搬过来
 * （它只依赖 [TopicViewModel] 的分页源，留在 Fragment 里只会逼 Compose 侧再套一层 AndroidView）。
 *
 * 与 Fragment 版的差别只有宿主形态：
 * - 生命周期作用域由 [LaunchedEffect] / [rememberCoroutineScope] 承担，原来靠 repeatOnLifecycle；
 * - 返回到列表、进漫画详情都靠回调上抛，本页不持有 NavController，也就与具体导航图无关；
 * - 系统栏内边距由外壳的 Scaffold 统一加过，不再自己调 immersionPadding。
 *
 * @param topicJson 路由参数里的专题 JSON（Navigation 已做过一次 URL 解码）。
 * @param onBack 返回列表。
 * @param onComicInfo 进入漫画详情，参数序为 (书名, 路径词)，与 [HomeRoute] 的入口一致。
 */
@Composable
fun TopicRoute(
    topicJson: String,
    onBack: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
) {
    val vm: TopicViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 参数解析失败说明路由拼错或数据来自旧页面：与 Fragment 版同一条处理路径，
    // 提示一句就退回列表，不留一个没有数据的空白页
    val topic = remember(topicJson) { topicJson.toTypeEntity<Topices>() }
    if (topic == null) {
        LaunchedEffect(topicJson) {
            toast(context.getString(mangaR.string.mangax_unknow_error))
            onBack()
        }
        return
    }

    // 标题与日期来自参数，第一帧就该有；等接口回来再补会先闪一下空标题。
    // 首屏进刷新态；但如果 VM 里已经有分页数据（从详情页返回、VM 还活着），就不再转圈，
    // 否则看起来像整页被重建了一次
    val sameTopicLoaded = vm.mTopicPathWord == topic.mPathWord && vm.mTopicFlowPage != null
    var state by remember(topic) {
        mutableStateOf(
            TopicUiState(
                title = "${topic.mJournal} ${topic.mPeriod}".trim(),
                subtitle = topic.mDatetimeCreated,
                brief = if (sameTopicLoaded) vm.mTopicBrief else "",
                isBriefVisible = sameTopicLoaded && vm.mTopicBriefLoaded,
                isRefreshing = !sameTopicLoaded,
            ),
        )
    }

    // 列表滚动位置提到宿主层、并随返回栈保存：从详情返回时不再回到顶部
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val host = remember { TopicPagerHost() }

    // 兜底计时器；不存下来就没法在回包到达时取消，指示器会一直转到超时
    var refreshTimeout by remember { mutableStateOf<Job?>(null) }

    /** 收尾：取消兜底计时器（isRefreshing 由调用点置 false） */
    fun finishRefresh() {
        refreshTimeout?.cancel()
        refreshTimeout = null
    }

    /**
     * 下拉刷新：点亮头部并让分页源重拉第一页，不清空已展示的内容。
     *
     * 成功 / 失败 / 超时三条路径都要把 isRefreshing 置回 false，回包可能永远不来，
     * 所以除了输出观察者还要挂一个兜底计时器。
     */
    fun refresh() {
        state = state.copy(isRefreshing = true, isError = false)
        refreshTimeout?.cancel()
        refreshTimeout =
            scope.launch {
                delay(REFRESH_TIMEOUT_MS)
                state = state.copy(isRefreshing = false)
            }
        host.refresh?.invoke()
        vm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.output，协程随组合树起落。
    // 必须放在下面的首屏请求之前，否则首屏那次请求的回包没人接。
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is TopicIntent.GetTopic ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            finishRefresh()
                            state = state.copy(isRefreshing = false, isError = true)
                        }.doOnSuccess {
                            finishRefresh()
                            state = state.copy(isRefreshing = false, isError = false)
                        }

                is TopicIntent.GetTopicInfo ->
                    intent.mViewState.doOnSuccess {
                        val brief =
                            intent.result
                                ?.let { element ->
                                    runCatching { element.jsonObject["brief"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                                }.orEmpty()
                        if (brief.isNotEmpty() && !vm.mTopicBriefLoaded) {
                            scope.launch {
                                // 回包可能是上一个专题的：切走后不能覆盖当前专题的简介缓存
                                if (vm.mTopicPathWord == intent.pathword) {
                                    // 简介可能是繁体：开了简繁转换就转一次（转换是 suspend 的，只能放协程里）。
                                    // 只转一次：列表每次刷新都会回到这里，重复转换会白跑 native
                                    val text =
                                        if (MangaXPreferencesConfig.mChineseConvert) {
                                            MangaXChineseConverter.convert(brief)
                                        } else {
                                            brief
                                        }
                                    vm.mTopicBrief = text
                                    vm.mTopicBriefLoaded = true
                                    state = state.copy(brief = text, isBriefVisible = true)
                                }
                            }
                        }
                    }
            }
        }
    }

    // 首屏转圈的兜底：专题接口卡住时不能让页面一直转。只有真的在刷新时才需要
    LaunchedEffect(vm, topic) {
        if (!state.isRefreshing) return@LaunchedEffect
        delay(FIRST_LOAD_TIMEOUT_MS)
        state = state.copy(isRefreshing = false)
    }

    // 首屏：同一专题从详情返回时直接恢复 VM 缓存的简介与流；进入新专题才重置并重新请求
    LaunchedEffect(vm, topic) {
        val sameTopicLoaded = vm.mTopicPathWord == topic.mPathWord && vm.mTopicFlowPage != null
        if (sameTopicLoaded) {
            state =
                state.copy(
                    brief = vm.mTopicBrief,
                    isBriefVisible = vm.mTopicBriefLoaded,
                    isRefreshing = false,
                    isError = false,
                )
            return@LaunchedEffect
        }
        vm.mTopicBrief = ""
        vm.mTopicBriefLoaded = false
        vm.mTopicPathWord = topic.mPathWord
        state = state.copy(brief = "", isBriefVisible = false, isRefreshing = true, isError = false)
        vm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
        // GetTopic 只实现带 lambda 的 dispatcher 重载：不带 lambda 会直接抛
        // 「Please use an overloaded function with a lambda」。分页流由列表宿主的
        // collectAsLazyPagingItems 收集，这里的 lambda 只需空实现。
        vm.input(TopicIntent.GetTopic(topic.mPathWord)) { }
    }

    TopicScreen(
        state = state,
        onBack = onBack,
        onRetry = { refresh() },
        list = {
            TopicList(
                pager = vm.mTopicFlowPage,
                isRefreshing = state.isRefreshing,
                onRefresh = { refresh() },
                onItemClick = { name, pathword -> onComicInfo(name, pathword) },
                host = host,
                listState = listState,
            )
        },
    )
}

/**
 * 列表宿主：LazyColumn + PullToRefreshBox。
 *
 * 条目卡片是 [TopicListItem]：封面按旧布局 `home_topic_rv.xml` 定宽横排，不随屏宽放大；
 * 容器在 Compose 侧，下拉刷新才有和卡片一致的手势与配色。
 * 分页与页脚重试仍由 PagingDataAdapter 的等价物（LazyPagingItems）负责。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopicList(
    pager: Flow<PagingData<TopicResult>>?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onItemClick: (name: String, pathword: String) -> Unit,
    host: TopicPagerHost,
    listState: LazyListState,
) {
    // 分页源要等第一次 GetTopic 回包才有，没有之前先占位
    if (pager == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val lazyItems = pager.collectAsLazyPagingItems()

    // 刷新入口回填给 Route；SideEffect 保证在每次成功组合后写入，
    // 这样点重试时拿到的一定是当前这一份分页源
    SideEffect {
        host.refresh = { lazyItems.refresh() }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            items(
                count = lazyItems.itemCount,
                key =
                    lazyItems.itemKey { item ->
                        "topic-${item.mPathWord.ifBlank { item.hashCode().toString() }}"
                    },
            ) { index ->
                val item = lazyItems[index]
                if (item != null) {
                    TopicListItem(
                        state =
                            TopicCardUiState(
                                name = item.mName,
                                author = item.mAuthor.joinToString { it.mName },
                                hot = formatHotValue(item.mPopular),
                                cover = item.mCover,
                            ),
                        // 缺书名或路径词时接口必然拿不到内容，不过去（与 Fragment 版同一条判断）
                        onClick = {
                            if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
                                onItemClick(item.mName, item.mPathWord)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TopicItemPlaceholder(lazyItems)
                }
            }
            // 分页页脚：加载中 / 失败重试
            val append = lazyItems.loadState.append
            if (append is LoadState.Loading || append is LoadState.Error) {
                item {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (append) {
                            is LoadState.Loading ->
                                CircularProgressIndicator(
                                    modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                                )

                            is LoadState.Error ->
                                TextButton(onClick = { lazyItems.retry() }) {
                                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                                }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

/** 与 [TopicListItem] 等高的占位行：左侧定宽封面 + 右侧文字区 + 底部分隔线。 */
@Composable
private fun TopicItemPlaceholder(
    paging: LazyPagingItems<*>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp5),
                    vertical = dimensionResource(baseR.dimen.base_dp7_5),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier =
                        Modifier
                            .width(dimensionResource(baseR.dimen.base_dp120))
                            .aspectRatio(3f / 4f)
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    TopicPlaceholderText(topicMatchedSp(baseR.dimen.base_sp11), maxLines = 2, minLines = 2)
                    Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
                    TopicPlaceholderText(topicMatchedSp(baseR.dimen.base_sp10), maxLines = 2)
                    Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
                    TopicPlaceholderText(topicMatchedSp(baseR.dimen.base_sp10), maxLines = 1)
                }
            }
            Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
            HorizontalDivider(
                thickness = dimensionResource(baseR.dimen.base_dp1),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
        if (paging.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { paging.retry() }) {
                Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
            }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }
    }
}

@Composable
private fun TopicPlaceholderText(
    fontSize: TextUnit,
    maxLines: Int,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
) {
    Text(
        text = uiString(UiR.string.base_ui_placeholder),
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
        color = Color.Transparent,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun topicMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
