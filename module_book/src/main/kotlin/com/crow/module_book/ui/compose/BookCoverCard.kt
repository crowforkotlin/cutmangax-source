package com.crow.module_book.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.core.content.ContextCompat
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.ui.compose.card.ComicCoverImage
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 封面卡片的显示内容。
 *
 * 只放 URL：加载中 / 进度 / 失败都是"这张图当前的状态"，由 [BookCoverCard] 自己维护，
 * 页面侧不需要（也不应该）知道进度条现在显示什么。
 */
data class BookCoverState(
    val cover: String = "",
)

/**
 * 详情页封面卡片（Compose 版），对应原来的 `book_info_cardview` 那一块：
 * MaterialCardView + 圆形进度 + 百分比文字 + ImageView。
 *
 * 尺寸沿用 `appComicCardWidth/Height`（按屏幕宽高算出来的像素值），这样和列表页卡片一致；
 * 圆角、描边、进度色改从主题取，换主题时不再需要 recreate。
 */
@Composable
fun BookCoverCard(
    state: BookCoverState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 详情页字号倍率：XML 侧由 MangaXUiScale 遍历 TextView 放大，Compose 不在那棵树里，得自己乘 */
    fontScale: Float = 1f,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val cardWidth = with(density) { appComicCardWidth.toDp() }

    Card(
        onClick = onClick,
        modifier = modifier.width(cardWidth).aspectRatio(3f / 4f),
        shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        border =
            BorderStroke(
                width = dimensionResource(baseR.dimen.base_dp1),
                color = Color(ContextCompat.getColor(context, mangaR.color.mangax_grey_400_40)),
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = dimensionResource(baseR.dimen.base_dp1)),
    ) {
        ComicCoverImage(
            url = state.cover,
            allowOriginal = false,
            // 内缩半个描边宽度，避免 1dp 描边压住封面边缘
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(dimensionResource(baseR.dimen.base_dp1) / 2f),
        )
    }
}
