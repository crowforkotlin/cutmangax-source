package com.crow.module_main.ui.compose.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.base.tools.extensions.BASE_ANIM_100L
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_main.R
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.releaseContentOrNull
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 版本历史页的三态。
 *
 * 旧实现把「加载中 / 加载失败 / 有数据」分别落在 SmartRefreshLayout、RecyclerView
 * 和错误 TextView 上，靠 isVisible 互相压制，组合一多就会出现两个控件同时可见。
 * 收敛成一份状态后，渲染只由它决定，不存在这种组合。
 */
data class UpdateHistoryUiState(
    /** 首次进入且还没有数据时为 true，用来显示整页的加载指示器。 */
    val isLoading: Boolean = false,
    /** 下拉刷新中，只驱动刷新指示器，不清空已有列表。 */
    val isRefreshing: Boolean = false,
    /** 最近一次请求失败；列表不清空，旧实现同样保留已展示的版本。 */
    val isError: Boolean = false,
    val releases: List<Release> = emptyList(),
)

/**
 * 版本历史（Compose 版）。
 *
 * 数据来自签名过的 `changelog.json`，列表顺序即发布顺序，页面不再做二次排序。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateHistoryScreen(
    state: UpdateHistoryUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiString(UiR.string.base_ui_history),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                },
                colors = MangaXThemeDefaults.topAppBarColors(),
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (state.isLoading && state.releases.isEmpty()) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    ReleaseList(releases = state.releases)
                }
                // 失败提示叠在列表上方而不是替换列表：旧实现在刷新失败时也保留已加载的版本，
                // 只多一行居中提示。
                if (state.isError) {
                    Text(
                        text = stringResource(R.string.main_update_error),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseList(releases: List<Release>) {
    // 逐条出现的节奏沿用旧实现：每插入一条等 100ms。
    // 版本历史最多十几条，这个停顿让页面进入时不至于一次性刷出一整屏文字。
    var visibleCount by remember(releases) { mutableIntStateOf(0) }
    LaunchedEffect(releases) {
        visibleCount = 0
        releases.forEachIndexed { index, _ ->
            visibleCount = index + 1
            delay(BASE_ANIM_100L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 没有卡片时留一个撑满的可滚动项：下拉刷新依赖子项的嵌套滚动，
        // 空 LazyColumn 收不到手势，加载失败后就没法重试了。
        if (releases.isEmpty()) {
            item { Box(Modifier.fillParentMaxSize()) }
        }
        items(
            items = releases.take(visibleCount),
            key = { it.versionCode },
        ) { release ->
            ReleaseCard(release)
        }
    }
}

@Composable
private fun ReleaseCard(release: Release) {
    // 统一判定正文是否可展示：null、空串与纯空白都按无正文处理，避免留下空白占位。
    val content = releaseContentOrNull(release.content)
    // 展开状态按 versionCode 记住；正文由非空变空时输入变化会重置为收起，移除旧展开状态。
    var expanded by rememberSaveable(release.versionCode, content != null) { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = MangaXThemeDefaults.backgroundCardColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Update,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = release.versionName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                // 无正文时不构造展开按钮与箭头图标，版本号与时间仍完整展示。
                if (content != null) {
                    val arrowRotation by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        animationSpec = tween(durationMillis = 300),
                        label = "release_arrow",
                    )
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowUp,
                            contentDescription =
                                if (expanded) {
                                    uiString(
                                        UiR.string.base_ui_collapse,
                                    )
                                } else {
                                    uiString(UiR.string.base_ui_expand)
                                },
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.rotate(arrowRotation),
                        )
                    }
                }
            }
            release.time?.let { time ->
                Text(
                    text = stringResource(R.string.main_update_time, time),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            // 无正文时不构造正文与展开动画，避免出现空白区域。
            if (content != null) {
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
                    )
                }
            }
        }
    }
}
