package com.crow.module_book.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.appComicCardWidth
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

    var loading by remember(state.cover) { mutableStateOf(true) }
    var failed by remember(state.cover) { mutableStateOf(false) }
    var progress by remember(state.cover) { mutableIntStateOf(0) }

    // 进度是按 URL 索引的全局监听：换封面或离开页面必须注销，否则这张 URL 会一直留在全局表里，
    // 之后同 URL 的请求会把进度回调打到已经销毁的页面上。
    DisposableEffect(state.cover) {
        val factory =
            if (state.cover.isNotEmpty()) {
                MangaXProgressFactory.createProgressListener(state.cover) { _, _, percentage, _, _ ->
                    progress = percentage
                }
            } else {
                null
            }
        onDispose { factory?.removeProgressListener()?.remove() }
    }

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
        Box(modifier = Modifier.fillMaxSize()) {
            // URL 还没拿到时不要发起请求：AsyncImage 对空 model 会立刻回调 onError，
            // 页面刚打开就会闪一下 -1%（旧实现此时显示的是 0% 的转圈）。
            if (state.cover.isNotEmpty()) {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(state.cover)
                            .allowHardware(false)
                            .build(),
                    imageLoader = app.imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHigh),
                    // 内缩半个描边宽度，避免 1dp 边框压住封面边缘
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(dimensionResource(baseR.dimen.base_dp1) / 2f),
                    onLoading = { loading = true },
                    onSuccess = { loading = false },
                    onError = {
                        loading = false
                        failed = true
                    },
                )
            }
            if (loading || failed) {
                CircularProgressIndicator(
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .size(dimensionResource(baseR.dimen.base_dp36)),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    // 失败时给 -1%：旧实现用它区分"还在下"和"下不来"，比一直停在 0% 有信息量
                    text = if (failed) "-1%" else MangaXProgressFactory.formateProgress(progress),
                    fontSize = detailScreenMatchedSp(baseR.dimen.base_sp10),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}
