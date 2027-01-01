package com.crow.module_home.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.card.ComicCoverImage
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.base.R as baseR

/**
 * 专题页的显示内容。
 *
 * 对应原来的 `home_fragment_topic.xml`：顶栏（返回 + 标题 + 日期）、专题简介、列表与错误提示。
 * 列表由调用方通过 [list] 传入宿主（见 [TopicRoute] 的 TopicList），本函数只负责它周围那层壳。
 *
 * 简介原来是 CoordinatorLayout 里一个可随列表滚走的头部（自定义的滚动 Behavior）。
 * Compose 侧没有等价的折叠容器，要复刻得给 AndroidView 接一层嵌套滚动桥接，
 * 收益不抵风险；这里改成固定在列表上方、最多十行，至少不会挤掉整屏。
 */
data class TopicUiState(
    val title: String = "",
    val subtitle: String = "",
    val brief: String = "",
    val isBriefVisible: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicScreen(
    state: TopicUiState,
    onBack: () -> Unit,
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
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription =
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_back),
                    )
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
            modifier =
                Modifier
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
 * 专题内一条作品的显示内容。
 *
 * 专题接口只给书名、作者、热度与封面，与搜索列表的卡片字段不同（没有章节、没有进度），
 * 所以单独一份状态，不硬套其它页面的卡片。
 */
data class TopicCardUiState(
    val name: String = "",
    val author: String = "",
    val hot: String = "",
    val cover: String = "",
)

/**
 * 专题封面占位比例（宽 / 高）。
 *
 * 站内漫画封面都是 849 × 1200，全项目共用这一个比例，等比裁切才不压扁人物。
 */
private const val TOPIC_COVER_ASPECT_RATIO = 3f / 4f

/**
 * 专题内的一条作品。
 *
 * 对应旧布局 `home_topic_rv.xml`：左侧封面卡片、右侧书名 / 作者 / 热度，底部整宽分隔线。
 * 旧图把封面定成 `@dimen/base_dp120` × `@dimen/base_dp168`（`tools:layout_*` 的预览值），
 * 右侧文字区从 `guideline` 的 0.36 处开始，即封面只占三成多宽度。
 *
 * 迁成 Compose 后套的是纵向列表卡片（封面 `fillMaxWidth` + 3:4），
 * 竖屏 380dp 宽时封面高 537dp，一张图占掉大半屏，所以这里按旧布局改回横排定宽：
 * 宽度锁在 `base_dp120`，高度由比例算出来（约 1.41 倍宽），不再随屏宽放大。
 */
@Composable
fun TopicListItem(
    state: TopicCardUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 书名可能是繁体：设置里开了简繁转换就转一次（转换是 suspend 的，只能放协程里）
    var name by remember(state.name) { mutableStateOf(state.name) }
    LaunchedEffect(state.name) {
        name =
            if (MangaXPreferencesConfig.mChineseConvert) {
                MangaXChineseConverter.convert(state.name)
            } else {
                state.name
            }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp5),
                    vertical = dimensionResource(baseR.dimen.base_dp7_5),
                ),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Card(
                modifier =
                    Modifier
                        .width(dimensionResource(baseR.dimen.base_dp120))
                        .aspectRatio(TOPIC_COVER_ASPECT_RATIO),
                shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                border =
                    BorderStroke(
                        width = dimensionResource(baseR.dimen.base_dp1),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = dimensionResource(baseR.dimen.base_dp1)),
            ) {
                ComicCoverImage(
                    url = state.cover,
                    // 内缩半个描边宽度，避免 1dp 边框压住封面边缘
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(dimensionResource(baseR.dimen.base_dp1) / 2f),
                )
            }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = dimensionResource(baseR.dimen.base_dp10)),
            ) {
                TopicLine(name, screenMatchedSp(baseR.dimen.base_sp11), maxLines = 2)
                Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
                TopicLine(state.author, screenMatchedSp(baseR.dimen.base_sp10), maxLines = 2)
                Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
                TopicLine(state.hot, screenMatchedSp(baseR.dimen.base_sp10), maxLines = 1)
            }
        }
        Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
        HorizontalDivider(
            thickness = dimensionResource(baseR.dimen.base_dp1),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/** 右侧信息的一行：书名允许折两行，作者与热度各一行 */
@Composable
private fun TopicLine(
    text: String,
    fontSize: TextUnit,
    maxLines: Int,
) {
    Text(
        text = text,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算成 Compose 的 sp。
 *
 * 同一份 dimens 在不同屏宽下取值不同（values-swXXXdp 各有一份），写死 sp 会和旁边
 * 仍是 XML 的控件差一截。这里只做单位换算，不再乘任何倍率：
 * `MangaXTheme` 已经在 LocalDensity 里做过全局缩放。
 */
@Composable
private fun screenMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
