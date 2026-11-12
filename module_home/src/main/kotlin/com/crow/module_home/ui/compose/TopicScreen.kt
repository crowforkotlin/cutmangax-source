package com.crow.module_home.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 专题页的显示内容。
 *
 * 对应原来的 `home_fragment_topic.xml`：顶栏（返回 + 标题 + 日期）、专题简介、列表与错误提示。
 * 列表仍是 RecyclerView（分页与回收由 PagingDataAdapter 负责），由调用方通过 [list] 传入宿主。
 * 下拉刷新由列表宿主里的 SmartRefreshLayout（View 层）接管：RecyclerView 在 AndroidView 里
 * 发不出 Compose 侧的嵌套滚动，PullToRefreshBox 收不到手势。
 *
 * 简介原来是 CoordinatorLayout 里一个可随列表滚走的头部（`MangaXNestedHeaderScrollBehavior`）。
 * Compose 侧没有等价的折叠容器，要复刻得给 AndroidView 接一层嵌套滚动桥接，
 * 收益不抵风险；这里改成固定在列表上方、最多十行，至少不会挤掉整屏。
 */
data class TopicUiState(
    val title: String = "",
    val subtitle: String = "",
    val brief: String = "",
    val isBriefVisible: Boolean = false,
    val isRefreshing: Boolean = false,
    /** 一条数据都没有且请求失败：盖一层可点重试的提示 */
    val isError: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicScreen(
    state: TopicUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    list: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = state.title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (state.subtitle.isNotEmpty()) {
                        Text(
                            text = state.subtitle,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 根视图已经按系统栏加过内边距，顶栏再吃一次会顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.isBriefVisible) BriefHeader(brief = state.brief)
                // 列表占掉简介之外剩下的高度：Column 里不写 weight 的话，
                // AndroidView 会按父容器的整高测量，把简介挤出屏幕
                Box(modifier = Modifier.weight(1f)) { list() }
            }
            if (state.isError) {
                Text(
                    text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable { onRetry() }
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
    }
}

/** 专题简介：上下各一条分隔线，正文最多十行（与原布局的 maxLines 一致）。 */
@Composable
private fun BriefHeader(brief: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = dimensionResource(baseR.dimen.base_dp1),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Text(
            text = brief,
            fontSize = screenMatchedSp(baseR.dimen.base_sp12),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 10,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimensionResource(baseR.dimen.base_dp10)),
        )
        HorizontalDivider(
            thickness = dimensionResource(baseR.dimen.base_dp1),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算成 Compose 的 sp。
 *
 * 同一份 dimens 在不同屏宽下取值不同（values-swXXXdp 各有一份），写死 sp 会和旁边
 * 仍是 XML 的控件差一截。这里只做单位换算，不再乘任何倍率：
 * `MangaXTheme` 已经在 LocalDensity 里做过全局缩放。
 */
@Composable
private fun screenMatchedSp(@DimenRes id: Int): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
