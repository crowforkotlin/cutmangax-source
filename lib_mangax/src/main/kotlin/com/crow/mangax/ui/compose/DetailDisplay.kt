package com.crow.mangax.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.mangax.R
import com.crow.mangax.ui.compose.theme.textOn

// 排序与视图切换共用同一组尺寸和线宽，避免不同入口的图标视觉重量漂移
internal val detailActionHitSize = 48.dp
internal val detailActionIconSize = 24.dp
internal val detailActionStrokeWidth = 1.8.dp
internal val detailActionCornerRadius = 10.dp

// 网格目标单格宽度；字体放大时同步放大，给大字号标题保留足够横向空间
private const val DETAIL_GRID_TARGET_CELL_DP = 120f

/**
 * 作品列表的视图与排序操作区。
 *
 * 两枚按钮都保持 48dp 命中区，图标线宽与配色统一取自主题；读屏文案由中英文资源按当前状态切换。
 */
@Composable
public fun DetailDisplayActions(
    descending: Boolean,
    grid: Boolean,
    onToggleSort: () -> Unit,
    onToggleGrid: () -> Unit,
) {
    val sortDescription =
        stringResource(
            if (descending) {
                R.string.mangax_detail_display_sort_asc
            } else {
                R.string.mangax_detail_display_sort_desc
            },
        )
    val gridDescription =
        stringResource(
            if (grid) {
                R.string.mangax_detail_display_to_list
            } else {
                R.string.mangax_detail_display_to_grid
            },
        )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        DisplayModeButton(
            grid = grid,
            description = gridDescription,
            onClick = onToggleGrid,
        )
        SortDirectionButton(
            descending = descending,
            description = sortDescription,
            onClick = onToggleSort,
        )
    }
}

/**
 * 列表/网格切换图标按钮，沿用排序按钮的 48dp 命中区、圆角与主题色。
 */
@Composable
public fun DisplayModeButton(
    grid: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val iconColor = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            Modifier
                .size(detailActionHitSize)
                .clip(RoundedCornerShape(detailActionCornerRadius))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(detailActionIconSize)) {
            val stroke = detailActionStrokeWidth.toPx()
            if (grid) {
                // 2x2 圆角方框描边，线宽与排序双箭头一致
                val side = size.minDimension
                val cell = side * 0.26f
                val gap = side * 0.10f
                val origin = (side - (cell * 2f + gap)) / 2f
                val corner = CornerRadius(side * 0.05f)
                for (row in 0 until 2) {
                    for (column in 0 until 2) {
                        drawRoundRect(
                            color = iconColor,
                            topLeft =
                                Offset(
                                    x = origin + column * (cell + gap),
                                    y = origin + row * (cell + gap),
                                ),
                            size = Size(cell, cell),
                            cornerRadius = corner,
                            style = Stroke(width = stroke, join = StrokeJoin.Round),
                        )
                    }
                }
            } else {
                // 三行列表：短圆点加横线，保持与网格图标相同的描边粗细
                val startX = size.width * 0.18f
                val markerEndX = size.width * 0.28f
                val lineStartX = size.width * 0.40f
                val lineEndX = size.width * 0.82f
                for (row in 0 until 3) {
                    val y = size.height * (0.25f + row * 0.25f)
                    drawLine(
                        color = iconColor,
                        start = Offset(startX, y),
                        end = Offset(markerEndX, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = iconColor,
                        start = Offset(lineStartX, y),
                        end = Offset(lineEndX, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

/**
 * 纯规则列数计算，供可组合函数与同包单测共用。
 *
 * 列表模式固定单列；网格按容器宽度与字体缩放折算，至少保留一列。
 */
public fun detailColumnCount(
    widthDp: Float,
    fontScale: Float,
    grid: Boolean,
): Int {
    if (!grid) return 1
    if (!widthDp.isFinite() || widthDp <= 0f) return 1
    val safeFontScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val cellWidthDp = DETAIL_GRID_TARGET_CELL_DP * safeFontScale
    return (widthDp / cellWidthDp).toInt().coerceAtLeast(1)
}

/**
 * 根据章节栏实际最大可用宽度计算列数。
 *
 * 列表固定 1 列；网格每格约 120dp，并随系统字体缩放同步放大，宽度不足时收敛到至少 1 列。
 */
@Composable
public fun detailColumnCount(
    width: Dp,
    grid: Boolean,
): Int {
    val fontScale = LocalDensity.current.fontScale
    return detailColumnCount(
        widthDp = width.value,
        fontScale = fontScale,
        grid = grid,
    )
}

/**
 * 网格中的章节卡片。
 *
 * 所有分格使用统一中性容器，当前章以 1dp 主题主色轮廓区分；保持至少 48dp 命中区，
 * 长标题最多两行省略，已下载标识继续可见。
 */
@Composable
public fun DetailGridTile(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    badge: String? = null,
) {
    val shape = RoundedCornerShape(8.dp)
    // 所有分格统一使用中性容器，避免高亮态的大面积饱和底色与详情页整体主题割裂
    val containerColor = MaterialTheme.colorScheme.surfaceContainer
    val primaryColor = MaterialTheme.colorScheme.primary
    // 与列表标题共用同一套高亮语义：当前章用主色，普通章用正文色
    val titleColor =
        if (highlighted) {
            primaryColor.textOn(containerColor)
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    // 仅当前章绘制 1dp 主题主色轮廓，普通章不附加边框；边框不参与测量
    val borderModifier =
        if (highlighted) {
            Modifier.border(width = 1.dp, color = primaryColor, shape = shape)
        } else {
            Modifier
        }
    Surface(
        modifier =
            modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .then(borderModifier)
                .clip(shape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(role = Role.Button, onClick = onClick).semantics { selected = highlighted }
                    } else {
                        Modifier
                    },
                ),
        shape = shape,
        color = containerColor,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null) {
                Surface(
                    modifier = Modifier.padding(top = 4.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}
