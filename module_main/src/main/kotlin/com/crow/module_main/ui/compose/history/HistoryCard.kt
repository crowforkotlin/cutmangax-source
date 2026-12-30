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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.getOriginalCover
import com.crow.mangax.tools.language.MangaXChineseConverter
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as baseR
import com.crow.module_main.R as mainR

/**
 * 浏览历史卡片的显示内容。
 *
 * 文案由适配器拼好（含「作者：」「已阅读至：」这类前缀），这里只负责展示与简繁转换。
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
 * 对应原来的 `main_history_rv.xml`：左侧封面卡片 + 右侧六行信息 + 底部整宽分隔线。
 * 漫画与小说两个列表共用这一份卡片，只是数据来源不同。
 */
@Composable
fun HistoryCard(
    state: HistoryCardUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val coverWidth = with(density) { appComicCardWidth.toDp() }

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

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 5.dp, vertical = 7.5.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Card(
                modifier = Modifier.width(coverWidth).aspectRatio(3f / 4f),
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
                        fontSize = screenMatchedSp(baseR.dimen.base_sp11),
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    HistorySourceBadge(text = uiString(mainR.string.main_history_source_cloud))
                }
                Spacer(Modifier.height(10.dp))
                HistoryLine(state.author, screenMatchedSp(baseR.dimen.base_sp10))
                Spacer(Modifier.height(10.dp))
                HistoryLine(state.hot, screenMatchedSp(baseR.dimen.base_sp10))
                Spacer(Modifier.height(10.dp))
                HistoryLine(state.time, screenMatchedSp(baseR.dimen.base_sp10))
                Spacer(Modifier.height(10.dp))
                HistoryLine(readed, screenMatchedSp(baseR.dimen.base_sp10), maxLines = 2)
                Spacer(Modifier.height(10.dp))
                HistoryLine(lastest, screenMatchedSp(baseR.dimen.base_sp10), maxLines = 2)
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 右侧信息的一行 */
@Composable
private fun HistoryLine(
    text: String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    maxLines: Int = 1,
) {
    Text(
        text = text,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

/**
 * 封面。
 *
 * 加载中沿用旧的百分比提示：图片加载器的 OkHttp 上挂着按 URL 索引的进度监听，
 * 卡片回收时必须注销，否则 URL 会一直留在全局表里。
 */
@Composable
private fun CoverImage(
    url: String,
    modifier: Modifier = Modifier,
) {
    var loading by remember(url) { mutableStateOf(true) }
    var progress by remember(url) { mutableIntStateOf(0) }
    val cover =
        remember(url) {
            if (MangaXPreferencesConfig.mCoverOriginal) getOriginalCover(url) else url
        }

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
        AsyncImage(
            model =
                ImageRequest
                    .Builder(LocalContext.current)
                    .data(cover)
                    .allowHardware(false)
                    .build(),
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
                modifier = Modifier.align(Alignment.Center).size(36.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = MangaXProgressFactory.formateProgress(progress),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算成 Compose 的 sp。
 */
@Composable
private fun screenMatchedSp(
    @androidx.annotation.DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
