package com.crow.mangax.ui.compose.card

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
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
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.base.R as baseR

/**
 * 列表页卡片的显示内容。
 *
 * 漫画与小说两个列表用的是同一份卡片布局，只是数据来源不同，所以状态也共用一份。
 */
data class ComicCardUiState(
    val name: String = "",
    val hot: String = "",
    val time: String = "",
    val cover: String = "",
)

/**
 * 漫画 / 小说列表卡片（Compose 版）。
 *
 * 封面比例取 849 / 1200（约 3 : 4），
 * 之前按屏幕算出的固定高度会把封面裁成偏方的比例，封面人物会被压扁。
 */
@Composable
fun ComicListCard(
    state: ComicCardUiState,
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
                .padding(horizontal = 5.dp, vertical = 7.5.dp),
    ) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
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
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        // 内缩半个描边宽度，让 1dp 描边落在图片外沿，不压住封面
                        .padding(dimensionResource(baseR.dimen.base_dp1) / 2f),
            )
        }
        CardTitle(
            text = name,
            fontSize = screenMatchedSp(baseR.dimen.base_sp11),
            maxLines = 2,
            minLines = 2,
            modifier = Modifier.padding(2.5.dp),
        )
        CardTitle(
            text = state.hot,
            fontSize = screenMatchedSp(baseR.dimen.base_sp10),
            maxLines = 1,
            modifier = Modifier.padding(bottom = 2.5.dp),
        )
        CardTitle(
            text = state.time,
            fontSize = screenMatchedSp(baseR.dimen.base_sp10),
            maxLines = 2,
        )
    }
}

/** 卡片下方的一行居中文字 */
@Composable
private fun CardTitle(
    text: String,
    fontSize: TextUnit,
    maxLines: Int,
    minLines: Int = 1,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth(),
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
            if (MangaXPreferencesConfig.mCoverOriginal) MangaXCoilViewHolder.getOriginalCover(url) else url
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
