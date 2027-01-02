package com.crow.module_home.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crow.mangax.ui.compose.card.WorkGridPlaceholder
import com.crow.mangax.ui.compose.resourceTextSize
import com.crow.module_home.R
import com.crow.base.R as baseR

private const val SKELETON_BANNERS = 5

/** 首屏使用真实页面的尺寸规则，加载结束后由内容替换。 */
@Composable
internal fun HomeLoadingSkeleton(
    viewportHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val loading = stringResource(baseR.string.base_ui_loading)
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading },
    ) {
        val banner = homeBannerStripLayout(maxWidth.value, viewportHeight.value, SKELETON_BANNERS)
        Column(Modifier.fillMaxWidth()) {
            if (banner != null) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HOME_BANNER_GAP.dp, Alignment.CenterHorizontally),
                    ) {
                        repeat(banner.visibleCount) {
                            HomeSkeletonBlock(
                                Modifier.width(banner.cardWidth.dp).height(banner.cardHeight.dp),
                                corner = 16.dp,
                            )
                        }
                    }
                    if (canScrollBannerStrip(SKELETON_BANNERS, banner)) {
                        BannerIndicator(position = 0, count = SKELETON_BANNERS - banner.visibleCount + 1)
                    }
                }
            }
            HomeSectionTitle(stringResource(R.string.home_recommend_comic))
            HomePosterStrip(loading = true) { width ->
                items(HOME_REC_LIMIT) { WorkGridPlaceholder(Modifier.width(width)) }
            }
            HomeMoreButton(onClick = null)
            HomeSectionTitle(stringResource(R.string.home_topic_comic))
            HomeTopicSkeleton(dimen10)
        }
    }
}

@Composable
private fun HomeTopicSkeleton(padding: Dp) {
    val titleSize = resourceTextSize(baseR.dimen.base_sp12)
    val density = LocalDensity.current
    val titleHeight = with(density) { titleSize.toDp() * 1.2f }
    val captionHeight = with(density) { padding.value.sp.toDp() * 1.2f }
    val heightLimit = LocalConfiguration.current.screenHeightDp * 0.30f
    HomeTopicGrid(HOME_TOPIC_LIMIT, padding) { _, cardWidth, modifier ->
        val bannerHeight = topicBannerHeight(cardWidth.value, TOPIC_BANNER_RATIO, heightLimit).dp
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            HomeSkeletonBlock(Modifier.fillMaxWidth().height(bannerHeight), corner = padding)
            Column(
                modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(2) {
                    HomeSkeletonBlock(Modifier.fillMaxWidth(0.5f).height(titleHeight), corner = 4.dp)
                }
            }
            HomeSkeletonBlock(Modifier.fillMaxWidth(0.25f).height(captionHeight), corner = 4.dp)
        }
    }
}

@Composable
private fun HomeSkeletonBlock(
    modifier: Modifier,
    corner: Dp,
) {
    Box(modifier.clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}
