package com.crow.mangax.ui.compose.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.crow.base.R as baseR

/**
 * 显示列表和详情共用的封面。调用方负责尺寸、描边及点击，避免图片抢占卡片焦点。
 *
 * 失败后保留占位，直到调用方提供新的地址或重新进入页面。
 */
@Composable
fun ComicCoverImage(
    url: String,
    modifier: Modifier = Modifier,
    allowOriginal: Boolean = true,
    contentDescription: String? = null,
    initialLoading: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val original = allowOriginal && MangaXPreferencesConfig.mCoverOriginal
    val cover =
        remember(url, original) {
            val trimmed = url.trim()
            if (original) getOriginalCover(trimmed) else trimmed
        }
    key(cover) {
        CoverRequest(cover, modifier, contentDescription, initialLoading, containerColor)
    }
}

@Composable
private fun CoverRequest(
    cover: String,
    modifier: Modifier,
    contentDescription: String?,
    initialLoading: Boolean,
    containerColor: Color,
) {
    val context = LocalContext.current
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
    var loading by remember { mutableStateOf(request != null) }
    var failed by remember { mutableStateOf(false) }
    val progress = remember { mutableIntStateOf(0) }

    // 每个可见封面持有自己的订阅，结束加载或离开时释放。
    DisposableEffect(cover, loading) {
        val listener =
            if (loading && cover.isNotEmpty()) {
                MangaXProgressFactory.createProgressListener(cover) { _, complete, percentage, _, totalBytes ->
                    if (!complete) progress.intValue = coverProgressPercent(percentage, totalBytes)
                }
            } else {
                null
            }
        onDispose { listener?.removeProgressListener()?.remove() }
    }

    val descriptionModifier =
        if (request == null && contentDescription != null) {
            Modifier.semantics { this.contentDescription = contentDescription }
        } else {
            Modifier
        }
    Box(
        modifier.background(containerColor).then(descriptionModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                imageLoader = app.imageLoader,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onLoading = {
                    failed = false
                    progress.intValue = 0
                    loading = true
                },
                onSuccess = {
                    failed = false
                    loading = false
                },
                onError = {
                    failed = true
                    loading = false
                },
            )
        }
        when {
            failed ->
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            request == null && initialLoading -> CoverLoading()
            request == null ->
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            loading -> CoverLoading(progress)
        }
    }
}

@Composable
private fun CoverLoading(progress: MutableIntState? = null) {
    val percent = progress?.intValue ?: 0
    val pixels = LocalContext.current.resources.getDimension(baseR.dimen.base_sp10)
    val density = LocalDensity.current
    val fontSize = with(density) { pixels.toSp() }
    val diameter = dimensionResource(baseR.dimen.base_dp36)
    val maxFontSize = with(density) { (diameter * 0.7f).toSp().value / 2f }
    Box(
        modifier = Modifier.size(diameter).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val strokeWidth = dimensionResource(baseR.dimen.base_dp3)
        val color = MaterialTheme.colorScheme.primary
        if (percent > 0) {
            CircularProgressIndicator(progress = { percent / 100f }, strokeWidth = strokeWidth, color = color)
        } else {
            CircularProgressIndicator(strokeWidth = strokeWidth, color = color)
        }
        if (percent > 0) {
            // 按圆环直径限制字号，避免大字号设置使百分比压住圆环。
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall,
                fontSize = minOf(fontSize.value, maxFontSize).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** 未知长度不显示百分比，按五个百分点更新以减少列表滚动时的重组。 */
internal fun coverProgressPercent(
    percentage: Int,
    totalBytes: Long,
): Int = if (totalBytes > 0 && percentage in 1..99) (percentage / 5) * 5 else 0
