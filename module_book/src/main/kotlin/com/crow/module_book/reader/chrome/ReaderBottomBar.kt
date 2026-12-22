@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.base.R as baseR

/** 缩略图尺寸：按常见单页的 3:2 比例，并相对屏幕高度收窄一档，保证一屏能排下十来张。 */
private val ThumbnailWidth = 64.dp
private val ThumbnailHeight = 96.dp

/**
 * 阅读器底栏：页码预览条 + 页码滑块。
 *
 * 预览条放在滑块上方、只在控件可见时显示，点任意一页直接跳过去——这与滑块
 * 走同一条 `SLIDE` 通道，所以各阅读模式的定位逻辑都不用改。
 *
 * 动作按钮（旋转 / 评论 / 亮度 / 溢出）已移到顶栏右上角，这里不再放。
 */
@Composable
fun ReaderBottomBar(
    page: Float,
    total: Float,
    pageUrls: List<String>,
    /** 右到左阅读：预览条与滑块都要反向，与纸书翻页方向一致。 */
    reverse: Boolean,
    onSeek: (Int) -> Unit,
    onPositioned: (androidx.compose.ui.geometry.Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MangaXThemeDefaults.pageBackground,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .onGloballyPositioned { onPositioned(it.boundsInWindow()) }
                    .padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
        ) {
            if (pageUrls.isNotEmpty()) {
                ReaderPageThumbnails(
                    pageUrls = pageUrls,
                    currentPage = page.toInt(),
                    reverse = reverse,
                    onPick = onSeek,
                )
            }

            ReaderPageSlider(
                page = page,
                total = total,
                reverse = reverse,
                onSeek = onSeek,
            )
        }
    }
}

/**
 * 页码预览条。
 *
 * 每个条目是「缩略图 + 页码」，当前页的页码带一层高亮底色。点缩略图直接跳页：
 * 一次点击就把阅读位置挪到那一页，不需要先选中再确认。
 *
 * 当前页变化时把列表滚到可见位置——否则翻过几页之后，预览条还停在开头，
 * 用户看不到自己现在在哪一页。
 */
@Composable
private fun ReaderPageThumbnails(
    pageUrls: List<String>,
    currentPage: Int,
    reverse: Boolean,
    onPick: (Int) -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(currentPage, pageUrls.size) {
        val index = (currentPage - 1).coerceIn(0, (pageUrls.size - 1).coerceAtLeast(0))
        if (pageUrls.isNotEmpty()) listState.animateScrollToItem(index)
    }

    LazyRow(
        state = listState,
        // 右到左阅读时整条反向排布：第 1 页在最右，向右滑是"往后翻"
        reverseLayout = reverse,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp10)),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        itemsIndexed(pageUrls) { index, url ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier =
                        Modifier
                            .width(ThumbnailWidth)
                            .height(ThumbnailHeight)
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp5)))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(
                                // 缩略图没有水波纹：拖动预览条时水波会闪，观感比点击反馈更吵
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onPick(index + 1) },
                ) {
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .padding(top = dimensionResource(baseR.dimen.base_dp2_5))
                            .width(dimensionResource(baseR.dimen.base_dp20))
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp2_5)))
                            .background(
                                if (currentPage == index + 1) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    androidx.compose.ui.graphics.Color.Transparent
                                },
                            ),
                ) {
                    Text(
                        text = (index + 1).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color =
                            if (currentPage == index + 1) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}

/**
 * 页码滑块。
 *
 * 取值范围与旧 `updateSliderValue` 一致：总页数 <= 1 时用 0..1，否则 1..总页数，步长 1 页。
 * 两端各显示一个页码（左当前、右总数），把滑块夹在中间，读数不必来回找。
 * 拖动中的页码用浮标显示——旧布局是 `app:labelBehavior="floating"`，Compose 的 Slider
 * 没有内置浮标，所以用 `collectIsDraggedAsState` 自己判断拖动状态再画一个。
 */
@Composable
private fun ReaderPageSlider(
    page: Float,
    total: Float,
    reverse: Boolean,
    onSeek: (Int) -> Unit,
) {
    val end = total.coerceAtLeast(1f)
    val start = if (end <= 1f) 0f else 1f
    val value = page.coerceIn(start, end)

    val interactionSource = remember { MutableInteractionSource() }
    val dragging by interactionSource.collectIsDraggedAsState()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(dimensionResource(baseR.dimen.base_dp44)),
    ) {
        Text(
            text = if (reverse) end.toInt().toString() else value.toInt().toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .width(dimensionResource(baseR.dimen.base_dp40))
                    .padding(start = dimensionResource(baseR.dimen.base_dp10)),
        )
        Box(modifier = Modifier.weight(1f)) {
            Slider(
                value = value,
                onValueChange = { onSeek(it.toInt()) },
                valueRange = start..end,
                interactionSource = interactionSource,
                thumb = { ReaderSliderThumb() },
                modifier =
                    Modifier
                        // 右到左：滑块整体翻转 180°，拖动方向与翻页方向一致
                        .graphicsLayer { if (reverse) rotationZ = 180f }
                        .fillMaxWidth()
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp2_5)),
            )
            if (dragging) {
                // 浮标：拖动时在滑块上方显示目标页，替代旧 Material Slider 的 labelBehavior
                Surface(
                    shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp5)),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Text(
                        text = value.toInt().toString() + " / " + end.toInt().toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier =
                            Modifier.padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp5),
                                vertical = dimensionResource(baseR.dimen.base_dp1),
                            ),
                    )
                }
            }
        }
        Text(
            text = if (reverse) value.toInt().toString() else end.toInt().toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .width(dimensionResource(baseR.dimen.base_dp40))
                    .padding(end = dimensionResource(baseR.dimen.base_dp10)),
        )
    }
}

/**
 * 滑块把手。
 *
 * 比 Material 默认的细长条更短更宽：默认是 4dp × 44dp，这里 6dp × 22dp
 * （长度减半、厚度加 50%），在深色底与密集的阅读界面上更好按、也更显眼。
 */
@Composable
fun ReaderSliderThumb(color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier =
            Modifier
                .size(width = 6.dp, height = 22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
    )
}
