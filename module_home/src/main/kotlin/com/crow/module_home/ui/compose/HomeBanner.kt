package com.crow.module_home.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_home.model.resp.homepage.Banner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.absoluteValue
import kotlin.math.sign

@Composable
fun Banner(
    duration: Long = 3000,
    _banners: State<List<Banner>>,
    onClick: (Banner) -> Unit,
    /** 第一张图加载完成后回报真实像素宽高，让宿主按图片比例定高 */
    onImageSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val banners by remember { _banners }
    val isBannerEmpty = banners.isEmpty()
    val pageCount = if (isBannerEmpty) 1 else banners.size
    val pageStart = Int.MAX_VALUE shr 1
    val pageStateBanner = rememberPagerState(initialPage = pageStart) { Int.MAX_VALUE }
    var pageIsDragging by remember { mutableStateOf(false) }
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
                    index = index,
                    pageCount = pageCount,
                    pageStart = pageStart,
                    pagerState = pageStateBanner,
                    banner = if (isBannerEmpty) null else banners[index],
                    bannerClick = onClick,
                    onImageSize = onImageSize,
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

    LaunchedEffect(key1 = Unit) {
        pageStateBanner.scrollToPage(pageStateBanner.currentPage)
        pageStateBanner.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pageIsDragging = true
                is PressInteraction.Release -> pageIsDragging = false
                is PressInteraction.Cancel -> pageIsDragging = false
                is DragInteraction.Start -> pageIsDragging = true
                is DragInteraction.Stop -> pageIsDragging = false
                is DragInteraction.Cancel -> pageIsDragging = false
            }
        }
    }

    if (pageIsDragging.not()) {
        LaunchedEffect(key1 = pageIsDragging) {
            try {
                while (isActive) {
                    delay(duration)
                    val current = pageStateBanner.currentPage
                    val nextPage = current + 1
                    if (pageIsDragging.not()) {
                        val toPage =
                            nextPage.takeIf { nextPage < pageStateBanner.pageCount }
                                ?: (current + pageStart + 1)
                        if (toPage > current) {
                            pageStateBanner.animateScrollToPage(toPage)
                        } else {
                            pageStateBanner.scrollToPage(toPage)
                        }
                    }
                }
            } catch (e: CancellationException) {
//                "HomeBanner ${e.message}".log(level = Log.ERROR)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BannerItem(
    banner: Banner?,
    bannerClick: (Banner) -> Unit,
    index: Int,
    pagerState: PagerState,
    pageCount: Int,
    pageStart: Int,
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
    // 创建一个状态来保存转换后的文本
    val convertedText = remember { mutableStateOf(banner?.mBrief ?: "") }

    if (MangaXPreferencesConfig.mChineseConvert && banner != null) {
        LaunchedEffect(banner.mBrief) {
            convertedText.value = MangaXChineseConverter.convert(banner.mBrief)
        }
    }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    // Calculate the absolute offset for the current page from the
                    // scroll position. We use the absolute value which allows us to mirror
                    // any effects for both directions
                    val pageOffset =
                        (
                            (
                                pageMapper(
                                    pageStart,
                                    pageCount,
                                    pagerState.currentPage,
                                ) - index
                            ) + pagerState.currentPageOffsetFraction
                        ).absoluteValue

                    // We animate the alpha, between 50% and 100%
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
                }.combinedClickable(
                    onClick = { banner?.let { bannerClick(banner) } },
                    onLongClick = null,
                ),
    ) {
        val request =
            ImageRequest
                .Builder(LocalContext.current)
                .data(
                    if (banner ==
                        null
                    ) {
                        null
                    } else {
                        getImageUrlByProxy(banner.mImgUrl.orEmpty())
                    },
                ).allowHardware(false)
                .build()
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
            text = convertedText.value,
            textMaxLine = 3,
            modifier =
                Modifier
                    .wrapContentSize()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp, start = 16.dp, end = 16.dp),
            outlineStokeTextStyle =
                getOutlineStokeTextStyle()
                    .copy(
                        textAlign = TextAlign.Center,
                        fontSize = 16.sp,
                    ),
            outlineFillTextStyle =
                getOutlineFillTextStyle()
                    .copy(
                        textAlign = TextAlign.Center,
                        fontSize = 16.sp,
                    ),
        )
    }
}

@Composable
private fun DrawOutlineText(
    text: String,
    textMaxLine: Int = Int.MAX_VALUE,
    textMinLine: Int = 1,
    textOverFlow: TextOverflow = TextOverflow.Ellipsis,
    modifier: Modifier,
    outlineFillTextStyle: TextStyle = getOutlineFillTextStyle(),
    outlineStokeTextStyle: TextStyle = getOutlineStokeTextStyle(),
) {
    val textMeasureStoke = rememberTextMeasurer()
    // 描边同样要自己带字体族：TextMeasurer 不读 LocalTextStyle
    val stokeStyle =
        if (outlineStokeTextStyle.fontFamily == null) {
            outlineStokeTextStyle.copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily)
        } else {
            outlineStokeTextStyle
        }
    // 填充那一遍是 Text 自己画的，显式 style 不吃 LocalTextStyle，也得补字体族：
    // 只补描边的话，Banner 大标题的描边是新字体、填充还是系统字体，两层字形对不上
    val fillStyle =
        if (outlineFillTextStyle.fontFamily == null) {
            outlineFillTextStyle.copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily)
        } else {
            outlineFillTextStyle
        }
    Text(
        text = text,
        maxLines = textMaxLine,
        minLines = textMinLine,
        overflow = textOverFlow,
        modifier =
            modifier
                .drawBehind {
                    drawText(
                        textMeasurer = textMeasureStoke,
                        text = text,
                        overflow = textOverFlow,
                        style = stokeStyle,
                    )
                },
        style = fillStyle,
    )
}

private fun getOutlineStokeTextStyle(): TextStyle =
    TextStyle(
        fontSize = 20.sp,
        color = Color.Black,
        drawStyle =
            Stroke(
                width = 12f,
                miter = 5f,
                join = StrokeJoin.Round,
            ),
    )

private fun getOutlineFillTextStyle(): TextStyle =
    TextStyle(
        fontSize = 20.sp,
        color = Color.White,
    )

private infix fun Int.floorMod(other: Int): Int =
    when (other) {
        0 -> this
        else -> this - floorDiv(other) * other
    }

private fun pageMapper(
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
    val inactiveColor = Color.Gray.copy(alpha = 0.5F)
    val activeColor =
        if (MangaXThemeExt.isDarkMode()) {
            Color.White
        } else {
            Color.Black
        }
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
