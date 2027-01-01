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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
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
import com.crow.mangax.ui.compose.BrowseGridStatus
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.BrowsePageRetry
import com.crow.module_home.model.intent.TopicIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.topic.TopicResult
import com.crow.module_home.ui.viewmodel.TopicViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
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

    // 先直接读取可观察的简介以订阅其变化，再按当前专题路径筛选，避免本地重复保存一份简介
    val currentBrief = vm.mTopicBrief
    val brief = if (vm.mTopicPathWord == topic.mPathWord) currentBrief.orEmpty() else ""
    val state =
        TopicUiState(
            title = "${topic.mJournal} ${topic.mPeriod}".trim(),
            subtitle = topic.mDatetimeCreated,
            brief = brief,
            isBriefVisible = brief.isNotEmpty(),
        )

    // 列表滚动位置提到宿主层、并随返回栈保存：从详情返回时不再回到顶部
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    // 分页列表内已完成去重与刷新，这里只负责专题身份校验、无分页源时的初始化与简介刷新
    fun refresh() {
        if (vm.mTopicPathWord != topic.mPathWord) return
        if (vm.mTopicFlowPage == null) {
            vm.input(TopicIntent.GetTopic(topic.mPathWord)) { }
        }
        if (!vm.isTopicInfoLoading(topic.mPathWord)) {
            vm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
        }
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.output，协程随组合树起落。
    // 必须放在下面的首屏请求之前，否则首屏那次请求的回包没人接。
    LaunchedEffect(vm, topic) {
        vm.output { intent ->
            if (intent !is TopicIntent.GetTopicInfo || intent.pathword != topic.mPathWord ||
                !vm.isCurrentInfo(intent.pathword, intent.requestId)
            ) {
                return@output
            }
            intent.mViewState
                .doOnSuccess {
                    val brief = intent.brief
                    if (brief != null && vm.mTopicPathWord == intent.pathword) {
                        scope.launch {
                            val text =
                                if (MangaXPreferencesConfig.mChineseConvert) {
                                    MangaXChineseConverter.convert(brief)
                                } else {
                                    brief
                                }
                            // 转换期间可能已切换专题或发起了同路径新请求，只允许当前请求写入
                            if (vm.mTopicPathWord == intent.pathword &&
                                vm.isCurrentInfo(intent.pathword, intent.requestId)
                            ) {
                                vm.mTopicBrief = text
                            }
                        }
                    }
                }.doOnError { _, _ ->
                    if (vm.mTopicPathWord == intent.pathword &&
                        vm.isCurrentInfo(intent.pathword, intent.requestId)
                    ) {
                        toast(context.getString(mangaR.string.mangax_loading_error))
                    }
                }
        }
    }

    // 首屏：同一专题从详情返回时直接恢复 VM 缓存的分页流；简介未成功取得时只补拉简介。
    // 进入新专题才重置并重新请求，同时清掉旧分页源，避免新专题首帧误用旧专题的数据。
    LaunchedEffect(vm, topic) {
        val sameTopicLoaded = vm.mTopicPathWord == topic.mPathWord && vm.mTopicFlowPage != null
        if (sameTopicLoaded) {
            if (vm.mTopicBrief == null && !vm.isTopicInfoLoading(topic.mPathWord)) {
                vm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
            }
            return@LaunchedEffect
        }
        vm.mTopicBrief = null
        vm.mTopicFlowPage = null
        vm.mTopicPathWord = topic.mPathWord
        if (!vm.isTopicInfoLoading(topic.mPathWord)) {
            vm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
        }
        // GetTopic 只实现带 lambda 的 dispatcher 重载：不带 lambda 会直接抛
        // 「Please use an overloaded function with a lambda」。分页流由列表宿主的
        // collectAsLazyPagingItems 收集，这里的 lambda 只需空实现。
        vm.input(TopicIntent.GetTopic(topic.mPathWord)) { }
    }

    TopicScreen(
        state = state,
        onBack = onBack,
        list = {
            TopicList(
                pager = vm.mTopicFlowPage.takeIf { vm.mTopicPathWord == topic.mPathWord },
                onRefresh = { refresh() },
                onItemClick = { name, pathword -> onComicInfo(name, pathword) },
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
    onRefresh: () -> Unit,
    onItemClick: (name: String, pathword: String) -> Unit,
    listState: LazyListState,
) {
    // 分页源由首次 GetTopic 创建，尚未创建前先占位
    if (pager == null) {
        BrowseGridStatus(refresh = null, onRetry = onRefresh)
        return
    }
    val lazyItems = pager.collectAsLazyPagingItems()

    Column(modifier = Modifier.fillMaxSize()) {
        if (lazyItems.itemCount > 0 && lazyItems.loadState.refresh is LoadState.Error) {
            BrowseInlineError(onRetry = { lazyItems.retry() })
        }
        PullToRefreshBox(
            isRefreshing = lazyItems.loadState.refresh is LoadState.Loading && lazyItems.itemCount > 0,
            // 刷新中重复下拉直接忽略，避免并发刷新分页源与简介
            onRefresh = {
                if (lazyItems.loadState.refresh !is LoadState.Loading) {
                    lazyItems.refresh()
                    onRefresh()
                }
            },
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
                if (lazyItems.itemCount == 0) {
                    item {
                        BrowseGridStatus(refresh = lazyItems.loadState.refresh, onRetry = { lazyItems.retry() })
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
                                    BrowsePageRetry { lazyItems.retry() }
                            }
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
            BrowsePageRetry { paging.retry() }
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
