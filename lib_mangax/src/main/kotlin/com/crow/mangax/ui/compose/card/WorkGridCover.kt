package com.crow.mangax.ui.compose.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.SkeletonLabel

/** 列数随设置与界面字号变化，宽度由网格测量时提供。 */
@Composable
public fun rememberWorkGridCells(grid: Boolean = true): GridCells {
    val preferred = MangaXPreferencesConfig.mGridColumns
    val fontScale = LocalDensity.current.fontScale
    val windowWidth = LocalConfiguration.current.screenWidthDp.toFloat()
    return remember(preferred, fontScale, windowWidth, grid) { MangaXGrid(preferred, fontScale, windowWidth, grid) }
}

/** 作品网格与占位共用比例，详情大图和专题横幅继续使用各自比例。 */
@Composable
public fun workGridCoverRatio(): Float = if (MangaXPreferencesConfig.mPosterCover) 9f / 16f else 3f / 4f

/** 短窗口和少列布局限制封面高度，避免一张图占满可用正文区域。 */
@Composable
public fun workGridCoverMaxWidth(): Dp {
    val height = (LocalConfiguration.current.screenHeightDp * 0.75f).coerceIn(140f, 420f)
    return (height * workGridCoverRatio()).dp
}

/** 转换开关变化时重新计算标题，避免复用旧的转换结果。 */
@Composable
public fun rememberWorkGridTitle(title: String): String {
    val convert = MangaXPreferencesConfig.mChineseConvert
    var display by remember(title, convert) { mutableStateOf(title) }
    if (convert && title.isNotBlank()) {
        LaunchedEffect(title, convert) { display = MangaXChineseConverter.convert(title) }
    }
    return display
}

/** 封面只加载一次，角标由调用方叠放以保留书架的选择和备注状态。 */
@Composable
public fun WorkGridCover(
    title: String,
    cover: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    allowOriginal: Boolean = true,
    titleBottomInset: Dp = 0.dp,
    author: String = "",
) {
    val poster = MangaXPreferencesConfig.mPosterCover
    val displayTitle = if (poster) rememberWorkGridTitle(title) else ""
    val displayAuthor = if (poster && author.isNotBlank()) rememberWorkGridTitle(author) else ""
    Card(
        modifier =
            Modifier
                .wrapContentWidth()
                .widthIn(
                    max = workGridCoverMaxWidth(),
                ).then(modifier)
                .fillMaxWidth()
                .aspectRatio(workGridCoverRatio()),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(Modifier.fillMaxSize()) {
            ComicCoverImage(url = cover, allowOriginal = allowOriginal, modifier = Modifier.fillMaxSize())
            if (poster && (displayTitle.isNotBlank() || displayAuthor.isNotBlank() || subtitle.isNotBlank())) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.15f to Color.Transparent,
                            0.45f to Color.Black.copy(alpha = 0.45f),
                            1f to Color.Black.copy(alpha = 0.9f),
                        ),
                    ),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp + titleBottomInset),
                ) {
                    if (displayTitle.isNotBlank()) {
                        Text(
                            text = displayTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (displayAuthor.isNotBlank()) {
                        Text(
                            text = displayAuthor,
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** 经典样式将文字放在封面下方，海报已在封面内显示。 */
@Composable
public fun WorkGridLabels(
    title: String,
    subtitle: String = "",
    author: String = "",
) {
    if (MangaXPreferencesConfig.mPosterCover) return
    val displayTitle = rememberWorkGridTitle(title)
    if (displayTitle.isNotBlank()) {
        Text(
            text = displayTitle,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (author.isNotBlank()) {
        Text(
            text = rememberWorkGridTitle(author),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (subtitle.isNotBlank()) {
        Text(
            text = subtitle,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 占位沿用真实封面比例；推荐卡片可额外预留作者与热度行。 */
@Composable
public fun WorkGridPlaceholder(
    modifier: Modifier = Modifier,
    showMetadata: Boolean = false,
) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .widthIn(max = workGridCoverMaxWidth())
                .fillMaxWidth()
                .aspectRatio(workGridCoverRatio())
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)),
        )
        if (!MangaXPreferencesConfig.mPosterCover) {
            if (showMetadata) {
                SkeletonLabel(
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    lines = 2,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                )
                SkeletonLabel(style = MaterialTheme.typography.labelMedium, lines = 1, widthFraction = 0.48f)
                SkeletonLabel(style = MaterialTheme.typography.labelMedium, lines = 1, widthFraction = 0.34f)
            } else {
                Text(
                    text = " ",
                    style = MaterialTheme.typography.titleMedium,
                    minLines = 2,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp).clearAndSetSemantics {},
                )
            }
        }
    }
}
