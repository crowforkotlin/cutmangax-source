package com.crow.mangax.ui.compose.card

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.crow.mangax.tools.extensions.resolveWorkListCoverWidth

/** 使用当前行宽计算封面，避免逐卡测量正文和回写尺寸。 */
private fun Modifier.workListCoverSize(
    fontScale: Float,
    windowHeight: Float,
): Modifier =
    layout { measurable, constraints ->
        val width =
            if (constraints.maxWidth == Constraints.Infinity) {
                168.dp.roundToPx()
            } else {
                resolveWorkListCoverWidth(constraints.maxWidth.toDp().value, windowHeight, fontScale).dp.roundToPx()
            }.coerceIn(constraints.minWidth, constraints.maxWidth)
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }

/** 作品图文行共用封面、文字层级与点击区域，角标由调用方叠放。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkListCard(
    title: String,
    cover: String,
    details: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    allowOriginal: Boolean = true,
    coverOverlay: @Composable BoxScope.() -> Unit = {},
) {
    val displayTitle = rememberWorkGridTitle(title)
    val fontScale = LocalDensity.current.fontScale
    val windowHeight = LocalConfiguration.current.screenHeightDp.toFloat()
    val firstDetail = details.indexOfFirst { it.isNotBlank() }
    Surface(
        modifier = modifier.wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 560.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { if (selected) this.selected = true }
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = onLongClickLabel)
                    .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .workListCoverSize(fontScale, windowHeight)
                    .aspectRatio(7f / 10f)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                ComicCoverImage(url = cover, allowOriginal = allowOriginal, modifier = Modifier.matchParentSize())
                coverOverlay()
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (displayTitle.isNotBlank()) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                details.forEachIndexed { index, detail ->
                    if (detail.isBlank()) return@forEachIndexed
                    Text(
                        text = detail,
                        modifier = Modifier.padding(top = if (index == firstDetail && displayTitle.isNotBlank()) 4.dp else 0.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (index == firstDetail) FontWeight.Medium else FontWeight.Normal,
                        color =
                            if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 占位沿用图文行的封面尺寸与间隔，避免加载时跳动。 */
@Composable
fun WorkListCardPlaceholder(modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .workListCoverSize(LocalDensity.current.fontScale, LocalConfiguration.current.screenHeightDp.toFloat())
                .aspectRatio(7f / 10f)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)),
        )
        Column(
            modifier = Modifier.weight(1f).padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.8f).height(18.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest))
            Box(Modifier.fillMaxWidth(0.55f).height(14.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest))
        }
    }
}
