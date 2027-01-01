package com.crow.module_home.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.module_home.model.resp.homepage.Banner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.sign

@Composable
fun Banner(
    duration: Long = 3000,
    _banners: State<List<Banner>>,
    autoScroll: Boolean,
    onClick: (Banner) -> Unit,
    /** 第一张图加载完成后回报真实像素宽高，让宿主按图片比例定高 */
    onImageSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val banners = _banners.value
    if (banners.isEmpty()) return
    if (banners.size == 1) {
        SelectionContainer {
            BannerItem(banner = banners.first(), bannerClick = onClick, onImageSize = onImageSize)
        }
        return
    }
    val pageCount = banners.size
    val pageStart = Int.MAX_VALUE shr 1
    val pageStateBanner = rememberPagerState(initialPage = pageStart) { Int.MAX_VALUE }
    val firstImage = banners.first().mImgUrl
    var previousFirstImage by rememberSaveable { mutableStateOf(firstImage) }
    LaunchedEffect(pageStateBanner, firstImage) {
        if (previousFirstImage != firstImage) {
            previousFirstImage = firstImage
            pageStateBanner.scrollToPage(pageStart)
        }
    }
    val pressSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .fillMaxWidth(),
    ) {
        HorizontalPager(
            state = pageStateBanner,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
        ) { page ->
            val index = pageMapper(pageStart, pageCount, page)
            SelectionContainer {
                BannerItem(
                    page = page,
                    pagerState = pageStateBanner,
                    banner = banners[index],
                    bannerClick = onClick,
                    pressSource = pressSource,
                    onImageSize = if (index == 0) onImageSize else null,
                )
            }
        }

        BanneIndicator(
            pagerState = pageStateBanner,
            dotWidth = 12.dp,
            dotHeight = 4.dp,
            dotSpacing = 8.dp,
            pageCount = pageCount,
            pageStart = pageStart,
            modifier =
                Modifier
                    .padding(bottom = 10.dp)
                    .align(Alignment.BottomCenter),
        )
    }

    BannerAutoScroll(pageStateBanner, pressSource, duration, banners, autoScroll)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BannerAutoScroll(
    pageStateBanner: PagerState,
    pressSource: MutableInteractionSource,
    duration: Long,
    banners: List<Banner>,
    autoScroll: Boolean,
) {
    val interacting =
        if (autoScroll) {
            val pressed by pressSource.collectIsPressedAsState()
            val dragged by pageStateBanner.interactionSource.collectIsDraggedAsState()
            pressed || dragged
        } else {
            false
        }
    if (!shouldAutoScrollBanner(autoScroll, interacting, banners.size)) return
    val pageStart = Int.MAX_VALUE shr 1
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, pageStateBanner, banners, duration) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                delay(duration.coerceAtLeast(1))
                // 手势可以取消滚动子任务，外层继续等待下一次完整间隔。
                coroutineScope {
                    launch {
                        val current = pageStateBanner.currentPage
                        if (current < pageStateBanner.pageCount - 1) {
                            pageStateBanner.animateScrollToPage(current + 1)
                        } else {
                            pageStateBanner.scrollToPage(pageStart + pageMapper(pageStart, banners.size, current + 1))
                        }
                    }.join()
                }
            }
        }
    }
}

internal fun shouldAutoScrollBanner(
    activeAndVisible: Boolean,
    interacting: Boolean,
    count: Int,
): Boolean = activeAndVisible && !interacting && count > 1

@Composable
fun BannerItem(
    banner: Banner,
    bannerClick: (Banner) -> Unit,
    page: Int = 0,
    pagerState: PagerState? = null,
    pressSource: MutableInteractionSource? = null,
    onImageSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val colors =
        listOf(
            // 沉浸式轮播：上下边缘用页面底色淡出，与图片自然衔接。
            // 不能用 primaryContainer，否则 banner 会被染上主题色，破坏沉浸感。
            MaterialTheme.colorScheme.surface,
            Color.Transparent,
            Color.Transparent,
            Color.Transparent,
            MaterialTheme.colorScheme.surface,
        )
    val displayTitle = rememberDisplayTitle(banner.mBrief)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    if (pagerState == null) return@graphicsLayer
                    val pageOffset =
                        ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue

                    alpha =
                        lerp(
                            start = 0.5f,
                            stop = 1f,
                            fraction = 1f - pageOffset.coerceIn(0f, 1f),
                        )

                    lerp(
                        start = 0.7f,
                        stop = 1f,
                        fraction = 1f - pageOffset.coerceIn(0f, 1f),
                    ).also { scale ->
                        scaleX = scale
                        scaleY = scale
                    }
                }.clickable(
                    interactionSource = pressSource,
                    indication = LocalIndication.current,
                    onClick = { bannerClick(banner) },
                ),
    ) {
        val context = LocalContext.current
        val imageUrl = banner.mImgUrl?.let { getImageUrlByProxy(it) }
        val request =
            remember(context, imageUrl) {
                ImageRequest
                    .Builder(context)
                    .data(imageUrl)
                    .allowHardware(false)
                    .build()
            }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(MaterialTheme.colorScheme.surface),
            // 图片真实宽高回报给 BannerHost：宿主按这个比例定高，
            // 比例一致时 Crop 就是刚好铺满，不会再把左右两侧切掉
            onSuccess = { state ->
                val image = state.result.image
                if (image.height > 0) onImageSize?.invoke(image.width, image.height)
            },
            modifier =
                Modifier
                    .matchParentSize()
                    .drawWithContent {
                        drawContent()
                        drawRect(brush = Brush.verticalGradient(colors))
                    },
        )
        DrawOutlineText(
            text = displayTitle,
            modifier =
                Modifier
                    .wrapContentSize()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp, start = 16.dp, end = 16.dp),
        )
    }
}

@Composable
private fun DrawOutlineText(
    text: String,
    modifier: Modifier,
) {
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier =
            modifier
                .drawBehind {
                    // 描边复用填充文字的排版结果，保持换行与省略位置一致。
                    layout?.let { drawText(it, color = Color.Black, drawStyle = Stroke(12f, join = StrokeJoin.Round)) }
                },
        style =
            TextStyle(
                color = Color.White,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            ),
    )
}

private infix fun Int.floorMod(other: Int): Int =
    when (other) {
        0 -> this
        else -> this - floorDiv(other) * other
    }

internal fun pageMapper(
    startPage: Int,
    pageCount: Int,
    index: Int,
): Int = (index - startPage) floorMod pageCount

@Composable
private fun BanneIndicator(
    pagerState: PagerState,
    dotWidth: Dp,
    dotHeight: Dp,
    dotSpacing: Dp,
    pageCount: Int,
    pageStart: Int,
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.onSurface
    val inactiveColor = activeColor.copy(alpha = 0.5f)
    val dotSpacingPx = (LocalDensity.current.run { dotSpacing.roundToPx() })
    val dotWidthPx = (LocalDensity.current.run { dotWidth.roundToPx() })
    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(dotSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pageCount) {
                Box(
                    modifier =
                        Modifier
                            .size(width = dotWidth, height = dotHeight)
                            .background(
                                color = inactiveColor,
                                shape = RoundedCornerShape(3.dp),
                            ),
                )
            }
        }

        Box(
            Modifier
                .offset {
                    val position = pageMapper(pageStart, pageCount, pagerState.currentPage)
                    val offset = pagerState.currentPageOffsetFraction
                    val next =
                        pageMapper(
                            pageStart,
                            pageCount,
                            pagerState.currentPage + offset.sign.toInt(),
                        )
                    val scrollPosition =
                        ((next - position) * offset.absoluteValue + position)
                            .coerceIn(
                                0f,
                                (pageCount - 1)
                                    .coerceAtLeast(0)
                                    .toFloat(),
                            )
                    IntOffset(
                        x = ((dotWidthPx + dotSpacingPx) * scrollPosition).toInt(),
                        y = 0,
                    )
                }.size(width = dotWidth, height = dotHeight)
                .background(
                    color = activeColor,
                    shape = RoundedCornerShape(3.dp),
                ),
        )
    }
}
