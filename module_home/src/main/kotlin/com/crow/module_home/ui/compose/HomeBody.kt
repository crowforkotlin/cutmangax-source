package com.crow.module_home.ui.compose

import android.view.Gravity
import android.widget.TextView
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.base.tools.extensions.dpToPx
import com.crow.base.tools.extensions.px2sp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_home.R
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Body(
    _recommend: MutableState<List<RecComicsResult>>,
    _topics: MutableState<List<Topices>>,
    onClickRecommendRefresh: () -> Unit,
    onClickOpenRecommend: () -> Unit,
    onClickRecomend: (name: String, pathword: String) -> Unit,
    onClickTopic: (topic: Topices) -> Unit
) {
    val context = LocalContext.current
    val dimen5 = dimensionResource(baseR.dimen.base_dp5)
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    val dimen48 = dimensionResource(baseR.dimen.base_dp48)
    val dimen16 = dimensionResource(baseR.dimen.base_dp16)
    val textMeasure = rememberTextMeasurer()
    Column {
        HomeHeader(
            title = context.getString(R.string.home_recommend_comic),
            painterSize = Size(dimen16.dpToPx, dimen16.dpToPx),
            textMeasurer = textMeasure,
            modifier = Modifier
                .padding(dimen5)
                .fillMaxWidth()
                .height(dimen48)
                .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp99)))
                .combinedClickable(
                    onClick = {},
                    onLongClick = null,
                ),
            titlePaddingStart = dimen5,
            textStyle = TextStyle(
                fontSize = dimensionResource(baseR.dimen.base_sp18).value.sp,
                fontWeight = FontWeight.Bold,
                // 分区标题用主题强调色，跟随调色板变化（与 Animeko 的分区标题一致）
                color = MaterialTheme.colorScheme.primary
            )
        )
        Recommend(_recommend, dimen10, dimen5, onClickRecomend, onClickRecommendRefresh)
        // 与详情页「阅读」同款：填充主色容器 + Material3 默认圆角，颜色随主题变化
        Button(
            onClick = onClickOpenRecommend,
            modifier = Modifier.fillMaxWidth().padding(top = dimen5, end = dimen10, start = dimen10),
        ) {
            Text(text = context.getString(R.string.home_more), fontWeight = FontWeight.Bold)
        }

        HomeHeader(
            title = context.getString(R.string.home_topic_comic),
            painterSize = Size(dimen16.dpToPx, dimen16.dpToPx),
            textMeasurer = textMeasure,
            modifier = Modifier
                .padding(dimen5)
                .fillMaxWidth()
                .height(dimen48)
                .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp99)))
                .combinedClickable(
                    onClick = { },
                    onLongClick = null,
                ),
            titlePaddingStart = dimen5,
            textStyle = TextStyle(
                fontSize = dimensionResource(baseR.dimen.base_sp18).value.sp,
                fontWeight = FontWeight.Bold,
                // 分区标题用主题强调色，跟随调色板变化（与 Animeko 的分区标题一致）
                color = MaterialTheme.colorScheme.primary
            )
        )
        Topic(_topics, dimen10, onClickTopic)
    }
}

@Composable
fun Recommend(
    _recommend: MutableState<List<RecComicsResult>>,
    dimen10: Dp,
    dimen5: Dp,
    onClick: (name: String, pathword: String) -> Unit,
    onLoadMore: () -> Unit,
) {
    val recommend by remember { _recommend }
    val listState = rememberLazyListState()
    // 预加载：视口里只剩最后一两张时再取一页，滑动过程中基本感觉不到加载
    LaunchedEffect(listState, recommend.size) {
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
        if (recommend.size < HOME_REC_LIMIT && lastVisible >= recommend.size - 2) onLoadMore()
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = dimen10),
        horizontalArrangement = Arrangement.spacedBy(dimen5),
    ) {
        itemsIndexed(recommend.take(HOME_REC_LIMIT)) { _, rec ->
            val comic = rec.mComic ?: return@itemsIndexed
            InfoCard(
                model = getImageUrlByProxy(getImageUrlByResolution(comic.mImageUrl.orEmpty())),
                _name = comic.mName,
                text = formatHotValue(comic.mPopular),
                modifier = Modifier.width((LocalConfiguration.current.screenWidthDp / 9).coerceIn(120, 190).dp),
                onClick = { onClick(comic.mName, comic.mPathWord) },
            )
        }
    }
}

@Composable
fun Topic(
    _topics: MutableState<List<Topices>>,
    dimen10: Dp,
    onClickTopic: (topic: Topices) -> Unit
) {
    var topics by remember { _topics }
    LaunchedEffect(topics) {
        if (topics.isNotEmpty()) {
            if (MangaXPreferencesConfig.mChineseConvert) {
                topics = topics.map { it.copy(mTitle = async(Dispatchers.IO) { MangaXChineseConverter.convert(it.mTitle) }.await()) }
            }
        }
    }
    when (val topicSize = topics.size) {
        0 -> {}
        in 1..<4 -> {
            val lastIndex = topicSize - 1
            repeat(topicSize) {
                val topic = if (it < topicSize) topics[it] else null
                TopicBannerCard(
                    model = getImageUrlByProxy(topic?.mImageUrl ?: ""),
                    _name = topic?.mTitle ?: "",
                    text = if (topic == null) "" else topic.mDatetimeCreated ?: "",
                    onClick = { topic?.let(onClickTopic) } ,
                    modifier = when(it) {
                        0 -> {
                            Modifier.fillMaxWidth().padding(start = dimen10, end = dimen10)
                        }
                        lastIndex -> {
                            Modifier.fillMaxWidth().padding(top = dimensionResource(baseR.dimen.base_dp15), bottom = dimen10, start = dimen10, end = dimen10)
                        }
                        else -> {
                            Modifier.fillMaxWidth().padding(top = dimensionResource(baseR.dimen.base_dp15), start = dimen10, end = dimen10)
                        }
                    }
                )
            }
        }
        else -> {
            val lastIndex = topicSize - 1
            repeat(4) {
                val topic = if (it < topicSize) topics[it] else null
                TopicBannerCard(
                    model = getImageUrlByProxy(topic?.mImageUrl ?: ""),
                    _name = topic?.mTitle ?: "",
                    onClick = { topic?.let(onClickTopic) },
                    text = if (topic == null) "" else topic.mDatetimeCreated ?: "",
                    modifier = when(it) {
                        0 -> {
                            Modifier.fillMaxWidth().padding(start = dimen10, end = dimen10)
                        }
                        lastIndex -> {
                            Modifier.fillMaxWidth().padding(top = dimensionResource(baseR.dimen.base_dp15), bottom = dimen10, start = dimen10, end = dimen10)
                        }
                        else -> {
                            Modifier.fillMaxWidth().padding(top = dimensionResource(baseR.dimen.base_dp15), start = dimen10, end = dimen10)
                        }
                    }
                )
            }
        }
    }
}

/**
 * 专题横幅的宽高比。
 *
 * 站内专题图是 **550×180** 的固定尺寸横图（3.06:1），按这个比例排版才不会裁切。
 * 不用图片自身的 intrinsicSize：代理/图床可能返回缩放后的变体，
 * 拿它算比例会在加载完成前后跳动，最后还未必等于原始比例。
 */
private const val TOPIC_BANNER_RATIO = 550f / 180f

/**
 * 专题横幅卡片。
 *
 * 专题图是横向 banner，不是 849×1200 的漫画封面。之前复用 [InfoCard]，
 * 会按封面比例排版：竖屏下一张图占满整屏、图还被裁成中间一条。
 *
 * 现在固定按 [TOPIC_BANNER_RATIO]（550:180）排版，图片地址也不做分辨率替换：
 * 框和图比例一致，[ContentScale.Crop] 就是「刚好铺满」，既不变形也不裁边。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopicBannerCard(
    model: String,
    _name: String,
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var name by remember { mutableStateOf(_name) }
    val context = LocalContext.current
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    if (MangaXPreferencesConfig.mChineseConvert) {
        LaunchedEffect(_name) {
            name = MangaXChineseConverter.convert(_name)
        }
    }
    Column(modifier = modifier) {
        // 框的高度按「实际加载到的图片」算：先按站内 550:180 占位，
        // 加载完成后用真实宽高换算比例。这样无论图床返回什么尺寸，
        // Crop 都等于刚好铺满 —— 不会放大裁边，也不会拉伸变形。
        var bannerRatio by remember { mutableStateOf(TOPIC_BANNER_RATIO) }
        AsyncImage(
            model = ImageRequest.Builder(context).data(model).allowHardware(false).build(),
            imageLoader = app.imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHighest),
            onSuccess = { state ->
                val image = state.result.image
                if (image.height > 0) {
                    bannerRatio = (image.width.toFloat() / image.height).coerceIn(0.5f, 6f)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bannerRatio)
                // 专题卡在宽屏上按比例会非常高，限个高度让版面更紧凑
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.30f).dp)
                .clip(RoundedCornerShape(dimen10))
                .border(
                    width = dimensionResource(baseR.dimen.base_dp1),
                    color = Color(ContextCompat.getColor(context, mangaR.color.mangax_grey_400_40)),
                    shape = RoundedCornerShape(dimen10),
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = null,
                ),
        )
        AndroidView(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            factory = { ctx ->
                TextView(ctx).apply {
                    maxLines = 2
                    minLines = 2
                    gravity = Gravity.CENTER
                    textSize = ctx.px2sp(ctx.resources.getDimension(baseR.dimen.base_sp12))
                }
            },
            update = { it.text = name },
        )
        Text(
            text = text,
            fontSize = dimen10.value.sp,
            style = TextStyle(fontWeight = FontWeight.Bold),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            minLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InfoCard(
    model: String,
    _name: String,
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var name by remember { mutableStateOf(_name) }
    val context = LocalContext.current
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    var progressVisibility by remember { mutableStateOf(true) }
    var progressPercentage by remember { mutableIntStateOf(0) }
    if(MangaXPreferencesConfig.mChineseConvert) {
        LaunchedEffect(Unit) {
            name = MangaXChineseConverter.convert(_name)
        }
    }
    MangaXProgressFactory.createProgressListener(model) { _, _, percentage, _, _ ->
        progressPercentage = percentage
    }
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(dimen10))
                .border(
                    width = dimensionResource(baseR.dimen.base_dp1),
                    color = Color(ContextCompat.getColor(context, mangaR.color.mangax_grey_400_40)),
                    shape = RoundedCornerShape(dimen10),
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = null,
                ),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(model).allowHardware(false).build(),
                imageLoader = app.imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHighest),
                // 内缩半个描边宽度，避免 1dp 边框压住封面边缘
                modifier = Modifier
                    .fillMaxSize()
                    .padding(dimensionResource(baseR.dimen.base_dp1) / 2f),
                onSuccess = {
                    progressVisibility = false
                },
                onError = {
                    progressVisibility = false
                },
                onLoading = {
                    progressVisibility = true
                }
            )
            if (progressVisibility) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
                Text(
                    text = MangaXProgressFactory.formateProgress(progressPercentage),
                    modifier = Modifier.align(Alignment.Center),
                    fontSize = dimen10.value.sp
                )
            }
        }
        AndroidView(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            factory = { context ->
                TextView(context).apply {
                    maxLines = 2
                    minLines = 2
                    gravity = Gravity.CENTER
                    textSize = context.px2sp(context.resources.getDimension(baseR.dimen.base_sp12))
                }
            },
            update = { it.text = name }
        )
        Text(
            text = text,
            fontSize = dimen10.value.sp,
            style = TextStyle(fontWeight = FontWeight.Bold),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            minLines = 1
        )
    }
}

@Composable
fun HomeHeader(
    title: String,
    painterSize: Size,
    textMeasurer: TextMeasurer,
    modifier: Modifier = Modifier,
    titlePaddingStart: Dp = Dp.Hairline,
    textStyle: TextStyle = TextStyle.Default
) {
    val dimen10 = dimensionResource(baseR.dimen.base_dp10).value
    // 渐变色由主题派生，而不是写死蓝色：换色系后标题前的圆角标记一起变
    val scheme = MaterialTheme.colorScheme
    val gradientBlue10 = scheme.primaryContainer
    val gradientBlue80 = scheme.primary
    val gradientBlue90 = scheme.primary.copy(alpha = 0.85f)
    Canvas(modifier = modifier) {
        drawRoundRect(
            cornerRadius = CornerRadius(99f, 99f),
            size = painterSize,
            topLeft = Offset(dimen10,  (size.height - painterSize.height) / 2f),
            brush = Brush.linearGradient(
                colors = listOf(gradientBlue90, gradientBlue80, gradientBlue10),
                start = Offset(0f, 0f),
                end = Offset(painterSize.width, painterSize.height)
            )
        )
        drawText(
            textMeasurer,
            title,
            style = textStyle,
            topLeft = Offset(
                dimen10 + titlePaddingStart.toPx() + painterSize.width,
                (size.height / 2f) - textMeasurer.measure(text = title, style = textStyle).size.height / 2f
            )
        )
    }
}

@Preview
@Composable
fun PreviewBody() {
    MangaXTheme {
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
    Text(
        text = text,
        maxLines = textMaxLine,
        minLines = textMinLine,
        overflow = textOverFlow,
        modifier = modifier.drawBehind {
            drawText(
                textMeasurer = textMeasureStoke,
                text = text,
                overflow = textOverFlow,
                style = outlineStokeTextStyle
            )
        },
        style = outlineFillTextStyle,
    )
}

private fun getOutlineStokeTextStyle(): TextStyle {
    return TextStyle(
        fontSize = 20.sp, color = Color.Black, drawStyle = Stroke(
            width = 12f, miter = 5f, join = StrokeJoin.Round
        )
    )
}

private fun getOutlineFillTextStyle(): TextStyle {
    return TextStyle(
        fontSize = 20.sp,
        color = Color.White,
    )
}

private infix fun Int.floorMod(other: Int): Int = when (other) {
    0 -> this
    else -> this - floorDiv(other) * other
}

/** 首页推荐最多露出的张数，更长的内容去「更多」页看 */
private const val HOME_REC_LIMIT = 24
