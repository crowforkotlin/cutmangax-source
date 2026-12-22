package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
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
import com.crow.module_bookshelf.R
import com.crow.base.R as baseR

/**
 * 书架卡片的显示内容。
 */
data class BookshelfCardUiState(
    val name: String = "",
    val time: String = "",
    val cover: String = "",
    /** 有未读更新时在封面右上角打角标；未登录时调用方直接传 false */
    val showNew: Boolean = false,
)

/**
 * 书架卡片（Compose 版）。
 *
 * 对应原来的 `bookshelf_fragment_rv.xml`：封面卡片 + 未读角标 + 书名 + 更新时间。
 * 封面比例取 849 / 1200（约 3 : 4）；
 * 颜色取 [MaterialTheme]，换主题色不需要 recreate；字号按 screenMatch 的 dimens 反算。
 */
@Composable
fun BookshelfCard(
    state: BookshelfCardUiState,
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
        // 用 BoxWithConstraints 拿到封面的实际宽度：NEW 角标的所有尺寸都按
        // scale = 封面宽 / 120dp 等比缩放，而不是固定 dp/sp（否则小卡片上会显得过大）
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
            val badgeScale = (maxWidth / BADGE_BASE_WIDTH).coerceIn(0.5f, 3f)
            Card(
                onClick = onClick,
                modifier = Modifier.fillMaxSize(),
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
            if (state.showNew) {
                NewBadge(
                    scale = badgeScale,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(
                                top = BADGE_EDGE_OFFSET * badgeScale,
                                end = BADGE_EDGE_OFFSET * badgeScale,
                            ),
                )
            }
        }
        Text(
            text = name,
            fontSize = screenMatchedSp(baseR.dimen.base_sp12),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().padding(2.5.dp),
        )
        Text(
            text = state.time,
            fontSize = screenMatchedSp(baseR.dimen.base_sp12),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
    }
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
 *
 * screenMatch 会按屏幕宽度生成 `values-swXXXdp`，同一份 `base_sp12` 在不同屏宽下并不相同；
 * 直接写死 sp 会和旁边仍是 XML 的控件差一截。
 */
@Composable
private fun screenMatchedSp(
    @androidx.annotation.DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}

/**
 * 封面右上角的 NEW 角标。
 *
 * 尺寸全部由 [scale] 决定（[scale] = 封面宽度 / 120dp），所以不同屏幕宽度、
 * 不同网格列数下角标与封面的比例保持一致；这里直接缩放 dp/sp 数值，
 * 而不是用 Modifier.scale()——后者不改变布局测量尺寸，会与相邻元素对不齐。
 *
 * 配色固定为品牌粉 + 白字白描边，深浅主题一致；不改动封面图片本身。
 */
@Composable
private fun NewBadge(
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier =
            modifier
                .shadow(elevation = BADGE_SHADOW * scale, shape = shape, clip = false)
                .background(color = BADGE_BACKGROUND, shape = shape)
                .border(width = BADGE_BORDER * scale, color = Color.White, shape = shape)
                .padding(
                    horizontal = BADGE_PADDING_H * scale,
                    vertical = BADGE_PADDING_V * scale,
                ),
    ) {
        Text(
            text = "NEW",
            color = Color.White,
            fontSize = (BADGE_FONT_SIZE.value * scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** 角标基准尺寸：封面宽度 120dp 时的取值，其它尺寸都由它乘以 scale 得到 */
private val BADGE_BASE_WIDTH = 120.dp
private val BADGE_FONT_SIZE = 12.sp
private val BADGE_PADDING_H = 8.dp
private val BADGE_PADDING_V = 3.dp
private val BADGE_BORDER = 1.5.dp
private val BADGE_SHADOW = 2.dp
private val BADGE_EDGE_OFFSET = 5.dp
private val BADGE_BACKGROUND = Color(0xFFF02B91)
