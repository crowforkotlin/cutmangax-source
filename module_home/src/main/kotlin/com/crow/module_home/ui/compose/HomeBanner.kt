package com.crow.module_home.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.module_home.R
import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.ui.viewmodel.HomeContentPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun Banner(
    banners: List<Banner>,
    layout: HomeBannerStripLayout,
    autoScroll: Boolean,
    onClick: (Banner) -> Unit,
    modifier: Modifier = Modifier,
    onImageSize: (width: Int, height: Int) -> Unit,
) {
    if (banners.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (!canScrollBannerStrip(banners.size, layout)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HOME_BANNER_GAP.dp, Alignment.CenterHorizontally),
            ) {
                banners.forEachIndexed { index, banner ->
                    BannerTile(banner, layout, onClick, if (index == 0) onImageSize else null)
                }
            }
        } else {
            val pager = rememberPagerState { banners.size }
            val firstImage = banners.first().mImgUrl?.trim()
            var previousFirstImage by remember(pager) { mutableStateOf(firstImage) }
            LaunchedEffect(pager, firstImage) {
                if (previousFirstImage != firstImage) {
                    previousFirstImage = firstImage
                    pager.scrollToPage(0)
                }
            }
            var touching by remember(pager) { mutableStateOf(false) }
            BannerAutoScroll(pager, autoScroll && !touching)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val density = LocalDensity.current
                val gapPx = with(density) { HOME_BANNER_GAP.dp.roundToPx() }
                val paddingPx = with(density) { layout.horizontalPadding.dp.roundToPx() }
                val availablePx = (constraints.maxWidth - 2 * paddingPx).coerceAtLeast(1)
                val pagePx = bannerPageWidth(availablePx, gapPx, layout.visibleCount)
                val stripPx = pagePx * layout.visibleCount + gapPx * (layout.visibleCount - 1)
                val pageWidthDp = with(density) { pagePx.toDp() }
                val stripWidthDp = with(density) { stripPx.toDp() }
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(pageWidthDp),
                    pageSpacing = HOME_BANNER_GAP.dp,
                    snapPosition = SnapPosition.Start,
                    modifier =
                        Modifier
                            .width(stripWidthDp)
                            .clipToBounds()
                            .pointerInput(pager) {
                                try {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        touching = true
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                if (event.changes.none { it.pressed }) break
                                            }
                                        } finally {
                                            touching = false
                                        }
                                    }
                                } finally {
                                    touching = false
                                }
                            },
                ) { page ->
                    BannerTile(banners[page], layout.copy(cardWidth = pageWidthDp.value), onClick, if (page == 0) onImageSize else null)
                }
            }
            val count = (banners.size - layout.visibleCount + 1).coerceAtLeast(2)
            val position = if (!pager.canScrollForward && pager.canScrollBackward) count - 1 else pager.currentPage.coerceAtMost(count - 1)
            BannerIndicator(position, count)
        }
    }
}

@Composable
private fun BannerAutoScroll(
    pager: PagerState,
    active: Boolean,
) {
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (!shouldAutoScrollBanner(active, dragged, pager.pageCount)) return
    LaunchedEffect(lifecycle, pager) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var forward = true
            while (isActive) {
                delay(3000)
                if (pager.isScrollInProgress) continue
                val step =
                    nextBannerStep(
                        current = pager.currentPage,
                        forward = forward,
                        canScrollForward = pager.canScrollForward,
                        canScrollBackward = pager.canScrollBackward,
                        pageCount = pager.pageCount,
                    )
                if (step != null) {
                    forward = step.forward
                    pager.animateScrollToPage(step.page)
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
private fun BannerTile(
    banner: Banner,
    layout: HomeBannerStripLayout,
    onClick: (Banner) -> Unit,
    onImageSize: ((width: Int, height: Int) -> Unit)?,
) {
    val context = LocalContext.current
    val url = banner.mImgUrl?.trim()?.let { getImageUrlByProxy(it) }
    val request =
        remember(context, url) {
            ImageRequest
                .Builder(context)
                .data(url)
                .allowHardware(false)
                .build()
        }
    val canOpen = HomeContentPolicy.canOpenBanner(banner)
    val fallbackDescription = stringResource(R.string.home_banner_open)
    Box(
        modifier =
            Modifier
                .size(width = layout.cardWidth.dp, height = layout.cardHeight.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xff151515))
                .then(
                    if (canOpen && banner.mBrief.isBlank()) {
                        Modifier.semantics { contentDescription = fallbackDescription }
                    } else {
                        Modifier
                    },
                ).then(
                    if (canOpen) {
                        Modifier.clickable { onClick(banner) }
                    } else {
                        Modifier
                    },
                ),
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alignment = Alignment.TopCenter,
            onSuccess = { state ->
                val image = state.result.image
                if (image.height > 0) onImageSize?.invoke(image.width, image.height)
            },
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        )
        Box(
            modifier =
                Modifier.fillMaxWidth().fillMaxHeight().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Transparent,
                        1f to Color(0xff151515),
                    ),
                ),
        )
        if (banner.mBrief.isNotBlank()) {
            Text(
                text = rememberDisplayTitle(banner.mBrief),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            )
        }
    }
}

@Composable
internal fun BannerIndicator(
    position: Int,
    count: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            Box(
                modifier =
                    Modifier.size(width = 8.dp, height = 3.dp).background(
                        color =
                            MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (position == index) 1f else 0.4f,
                            ),
                        shape = RoundedCornerShape(3.dp),
                    ),
            )
        }
    }
}
