package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.getOriginalCover
import com.crow.mangax.tools.language.MangaXChineseConverter
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as baseR
import com.crow.module_main.R as mainR

private const val COVER_WIDTH_FRACTION = 0.26f
private val coverMaxWidth = 96.dp

/**
 * 浏览历史卡片的显示内容。
 *
 * 文案由上层拼好（含「作者：」「已阅读至：」这类前缀），这里只负责展示与简繁转换。
 */
data class HistoryCardUiState(
    val name: String = "",
    val author: String = "",
    val hot: String = "",
    val time: String = "",
    val readed: String = "",
    val lastest: String = "",
    val cover: String = "",
)

/**
 * 浏览历史卡片（Compose 版）。
 *
 * 左侧封面卡片 + 右侧六行信息 + 底部整宽分隔线。
 * 漫画与小说两个列表共用这一份卡片，只是数据来源不同。
 */
@Composable
fun HistoryCard(
    state: HistoryCardUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 书名、已读章节、最新章节要跟随简繁转换设置（转换是 suspend 的，只能放协程里）
    var name by remember(state.name) { mutableStateOf(state.name) }
    var readed by remember(state.readed) { mutableStateOf(state.readed) }
    var lastest by remember(state.lastest) { mutableStateOf(state.lastest) }
    LaunchedEffect(state.name, state.readed, state.lastest) {
        val convert = MangaXPreferencesConfig.mChineseConvert
        name = if (convert) MangaXChineseConverter.convert(state.name) else state.name
        readed = if (convert) MangaXChineseConverter.convert(state.readed) else state.readed
        lastest = if (convert) MangaXChineseConverter.convert(state.lastest) else state.lastest
    }

    val infoStyle = MaterialTheme.typography.bodySmall
    val infoColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = uiString(mainR.string.main_history_card_open_detail),
                    onClick = onClick,
                ).padding(horizontal = 5.dp, vertical = 7.5.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Card(
                modifier =
                    Modifier
                        // 封面宽度取当前行可用宽度的比例并设上限，避免窄容器里按整屏宽度挤占文字
                        .layout { measurable, constraints ->
                            val width =
                                historyCoverWidth(
                                    availableWidth = constraints.maxWidth,
                                    maxWidth = coverMaxWidth.roundToPx(),
                                ).coerceIn(constraints.minWidth, constraints.maxWidth)
                            val placeable =
                                measurable.measure(
                                    constraints.copy(minWidth = width, maxWidth = width),
                                )
                            layout(placeable.width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }.aspectRatio(3f / 4f),
                shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                border =
                    BorderStroke(
                        width = dimensionResource(baseR.dimen.base_dp1),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = dimensionResource(baseR.dimen.base_dp1)),
            ) {
                CoverImage(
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
                        .padding(start = 10.dp),
            ) {
                // 标题与来源角标同行，标题占剩余宽度，窄屏或大字号时优先省略标题
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryLine(
                        text = name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    HistorySourceBadge(text = uiString(mainR.string.main_history_source_cloud))
                }
                Spacer(Modifier.height(6.dp))
                HistoryLine(state.author, infoStyle, infoColor)
                Spacer(Modifier.height(4.dp))
                HistoryLine(state.hot, infoStyle, infoColor)
                Spacer(Modifier.height(4.dp))
                HistoryLine(state.time, infoStyle, infoColor)
                Spacer(Modifier.height(4.dp))
                HistoryLine(readed, infoStyle, infoColor, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                HistoryLine(lastest, infoStyle, infoColor, maxLines = 2)
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 按可用宽度与上限计算封面宽度（像素），供卡片布局和纯逻辑测试复用。 */
internal fun historyCoverWidth(
    availableWidth: Int,
    maxWidth: Int,
): Int {
    if (availableWidth <= 0 || maxWidth <= 0) return 0
    val fractionWidth = (availableWidth * COVER_WIDTH_FRACTION).roundToInt()
    return fractionWidth.coerceAtMost(maxWidth).coerceIn(0, availableWidth)
}

/** 右侧信息的一行 */
@Composable
private fun HistoryLine(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier.fillMaxWidth(),
    maxLines: Int = 1,
) {
    Text(
        text = text,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        color = color,
        modifier = modifier,
    )
}

/**
 * 封面。
 *
 * 加载中沿用旧的百分比提示：图片加载器按 URL 索引进度监听，
 * 卡片回收时必须注销，否则 URL 会一直留在全局表里。
 */
@Composable
private fun CoverImage(
    url: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cover =
        remember(url) {
            if (url.isNotEmpty() && MangaXPreferencesConfig.mCoverOriginal) getOriginalCover(url) else url
        }
    val request =
        remember(context, cover) {
            if (cover.isEmpty()) {
                null
            } else {
                ImageRequest
                    .Builder(context)
                    .data(cover)
                    .allowHardware(false)
                    .build()
            }
        }
    var loading by remember(cover) { mutableStateOf(cover.isNotEmpty()) }
    var progress by remember(cover) { mutableIntStateOf(0) }

    DisposableEffect(cover) {
        val factory =
            if (cover.isNotEmpty()) {
                MangaXProgressFactory.createProgressListener(cover) { _, _, percentage, _, _ ->
                    progress = percentage
                }
            } else {
                null
            }
        onDispose { factory?.removeProgressListener()?.remove() }
    }

    Box(modifier) {
        if (request != null) {
            AsyncImage(
                model = request,
                imageLoader = app.imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxSize(),
                onLoading = { loading = true },
                onSuccess = { loading = false },
                onError = { loading = false },
            )
            if (loading) {
                CircularProgressIndicator(
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .size(36.dp)
                            .clearAndSetSemantics {},
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = MangaXProgressFactory.formateProgress(progress),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .clearAndSetSemantics {},
                )
            }
        }
    }
}
