package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.crow.mangax.ui.compose.card.ComicCoverImage
import com.crow.base.R as baseR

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
 * 尺寸由调用方按实际容器宽度指定，高度保持封面比例；
 * 圆角、描边、进度色改从主题取，换主题时不再需要 recreate。
 */
@Composable
fun BookCoverCard(
    state: BookCoverState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.aspectRatio(3f / 4f),
        shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        elevation = CardDefaults.cardElevation(defaultElevation = dimensionResource(baseR.dimen.base_dp1)),
    ) {
        ComicCoverImage(
            url = state.cover,
            allowOriginal = false,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
