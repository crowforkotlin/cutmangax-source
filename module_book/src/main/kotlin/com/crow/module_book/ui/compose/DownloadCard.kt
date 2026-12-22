package com.crow.module_book.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.base.R as baseR

/**
 * 下载管理卡片的数据。
 *
 * @param title 作品名；为空时由调用方兜底成 uuid 前几位。
 * @param subtitle 小说卷名；漫画没有这一行。
 * @param cover 封面 URL，取自详情缓存；为空时显示占位色块。
 */
data class DownloadCardUiState(
    val title: String = "",
    val subtitle: String? = null,
    val cover: String? = null,
)

/**
 * 下载管理卡片（Compose 版）。
 *
 * 与书架卡片同构：圆角卡片装封面、下方两行文字；点击进详情，长按删除缓存。
 * 封面比例沿用 849 / 1200，避免平板横屏时被拉成巨幅。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DownloadCard(
    state: DownloadCardUiState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 5.dp, vertical = 7.5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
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
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(LocalContext.current)
                        .data(state.cover?.takeIf { it.isNotBlank() })
                        .allowHardware(false)
                        .build(),
                imageLoader = app.imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHigh),
                error = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        // 内缩半个描边宽度，避免 1dp 边框压住封面边缘
                        .padding(dimensionResource(baseR.dimen.base_dp1) / 2f),
            )
        }
        Text(
            text = state.title,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(2.5.dp),
        )
        if (!state.subtitle.isNullOrBlank()) {
            Text(
                text = state.subtitle,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.5.dp),
            )
        }
    }
}
