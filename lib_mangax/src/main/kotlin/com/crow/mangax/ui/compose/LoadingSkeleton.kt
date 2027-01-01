package com.crow.mangax.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.ui.compose.card.WorkGridPlaceholder
import com.crow.mangax.ui.compose.card.WorkListCardPlaceholder
import com.crow.mangax.ui.compose.card.rememberWorkGridCells
import com.crow.base.R as baseR

private const val SKELETON_CARD_COUNT = 24

@Composable
private fun SkeletonBlock(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clearAndSetSemantics {},
    )
}

@Composable
private fun SkeletonCard(
    modifier: Modifier = Modifier,
    announce: Boolean = false,
    grid: Boolean = true,
) {
    val loading = if (announce) stringResource(baseR.string.base_ui_loading) else null
    val placeholder = modifier.clearAndSetSemantics { if (loading != null) contentDescription = loading }
    if (grid) WorkGridPlaceholder(placeholder) else WorkListCardPlaceholder(placeholder)
}

/** 使用所在网格的列宽与间距，限制占位数量以控制首屏开销。 */
fun LazyGridScope.loadingSkeletonItems(grid: Boolean = true) {
    items(count = SKELETON_CARD_COUNT) { index ->
        SkeletonCard(Modifier.fillMaxWidth(), announce = index == 0, grid = grid)
    }
}

@Composable
fun LoadingSkeletonGrid(
    modifier: Modifier = Modifier,
    grid: Boolean = true,
) {
    LazyVerticalGrid(
        columns = rememberWorkGridCells(grid),
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = false,
        contentPadding = PaddingValues(horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
        verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
    ) {
        loadingSkeletonItems(grid)
    }
}

/** 首页位于纵向滚动容器中，使用有限数量的横向占位避免嵌套滚动。 */
@Composable
fun LoadingHomeSkeleton(modifier: Modifier = Modifier) {
    val loading = stringResource(baseR.string.base_ui_loading)
    BoxWithConstraints(modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading }) {
        val count = (maxWidth.value / 140).toInt().coerceIn(2, 5)
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkeletonBlock(Modifier.fillMaxWidth(0.3f).height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(count) { SkeletonCard(Modifier.weight(1f)) }
            }
            SkeletonBlock(Modifier.fillMaxWidth(0.3f).height(20.dp))
            SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(550f / 180f))
        }
    }
}

/** 历史记录采用横向封面和信息行，避免占位改变真实列表的滚动位置。 */
@Composable
fun LoadingHistorySkeleton(modifier: Modifier = Modifier) {
    val loading = stringResource(baseR.string.base_ui_loading)
    Column(
        modifier = modifier.fillMaxWidth().padding(8.dp).clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(4) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBlock(Modifier.width(80.dp).aspectRatio(3f / 4f))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(4) { line ->
                        SkeletonBlock(Modifier.fillMaxWidth(if (line == 0) 0.9f else 0.65f).height(12.dp))
                    }
                }
            }
        }
    }
}

/** 详情占位随实际内容栏宽度调整，避免宽屏封面过大。 */
@Composable
fun LoadingDetailSkeleton(modifier: Modifier = Modifier) {
    val loading = stringResource(baseR.string.base_ui_loading)
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading },
    ) {
        val coverWidth = (maxWidth * 0.36f).coerceIn(72.dp, 160.dp)
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBlock(Modifier.width(coverWidth).aspectRatio(3f / 4f))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(4) { index ->
                        SkeletonBlock(Modifier.fillMaxWidth(if (index == 0) 0.9f else 0.65f).height(14.dp))
                    }
                }
            }
            SkeletonBlock(Modifier.fillMaxWidth().height(36.dp))
            repeat(3) { index ->
                SkeletonBlock(Modifier.fillMaxWidth(if (index == 2) 0.6f else 1f).height(12.dp))
            }
        }
    }
}
