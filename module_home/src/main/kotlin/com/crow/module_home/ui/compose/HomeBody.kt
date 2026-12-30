package com.crow.module_home.ui.compose

import android.text.TextUtils
import android.view.Gravity
import android.widget.TextView
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.res.stringResource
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.crow.base.application.app
import com.crow.base.tools.extensions.WindowSizeClass
import com.crow.base.tools.extensions.dpToPx
import com.crow.base.tools.extensions.px2sp
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.font.MangaXFontRepository
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_home.R
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import kotlinx.coroutines.flow.distinctUntilChanged
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Body(
    recommendFailed: Boolean,
    _recommend: MutableState<List<RecComicsResult>>,
    _topics: MutableState<List<Topices>>,
    onClickRecommendRefresh: () -> Unit,
    onClickRecommendRetry: () -> Unit,
    onClickOpenRecommend: () -> Unit,
    onClickRecomend: (name: String, pathword: String) -> Unit,
    onClickTopic: (topic: Topices) -> Unit,
) {
    val context = LocalContext.current
    val dimen5 = dimensionResource(baseR.dimen.base_dp5)
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    Column {
        HomeSectionTitle(text = stringResource(R.string.home_recommend_comic))
        Recommend(_recommend, dimen10, dimen5, onClickRecomend, onClickRecommendRefresh)
        if (recommendFailed) BrowseInlineError(onRetry = onClickRecommendRetry)
        // 与详情页「阅读」同款：填充主色容器 + Material3 默认圆角，颜色随主题变化
        Button(
            onClick = onClickOpenRecommend,
            modifier = Modifier.fillMaxWidth().padding(top = dimen5, end = dimen10, start = dimen10),
        ) {
            Text(text = context.getString(R.string.home_more), fontWeight = FontWeight.Bold)
        }

        HomeSectionTitle(text = stringResource(R.string.home_topic_comic))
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
    val recommend by remember(_recommend) { derivedStateOf { _recommend.value.take(HOME_REC_LIMIT) } }
    val listState = rememberLazyListState()
    // 用 snapshotFlow 真正监听横向滚动末项索引，避免 LaunchedEffect 只在首帧跑一次
    LaunchedEffect(listState) {
        snapshotFlow {
            val total = _recommend.value.size
            val lastVisible =
                listState.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: -1
            lastVisible to total
        }.distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (lastVisible >= 0 && total > 0 && total < HOME_REC_LIMIT && lastVisible >= total - 2) {
                    onLoadMore()
                }
            }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cardWidth = (maxWidth / 9).coerceIn(120.dp, 190.dp)
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = dimen10),
            horizontalArrangement = Arrangement.spacedBy(dimen5),
        ) {
            itemsIndexed(recommend) { _, rec ->
                val comic = rec.mComic ?: return@itemsIndexed
                InfoCard(
                    model = getImageUrlByProxy(getImageUrlByResolution(comic.mImageUrl.orEmpty())),
                    _name = comic.mName,
                    text = formatHotValue(comic.mPopular),
                    modifier = Modifier.width(cardWidth),
                    onClick = { onClick(comic.mName, comic.mPathWord) },
                )
            }
        }
    }
}

@Composable
fun Topic(
    _topics: MutableState<List<Topices>>,
    dimen10: Dp,
    onClickTopic: (topic: Topices) -> Unit,
) {
    val visibleTopics by remember(_topics) { derivedStateOf { _topics.value.take(4) } }
    if (visibleTopics.isEmpty()) return
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isWide = maxWidth >= WindowSizeClass.WIDTH_MEDIUM.dp
        if (isWide) {
            val topicRows = remember(visibleTopics) { visibleTopics.chunked(2) }
            // 宽屏改为紧凑双列，避免 4 张 550×180 横幅铺满全宽纵向撑太高
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = dimen10, end = dimen10, bottom = dimen10),
                verticalArrangement = Arrangement.spacedBy(dimen10),
            ) {
                topicRows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimen10),
                    ) {
                        rowItems.forEach { topic ->
                            TopicBannerCard(
                                model = getImageUrlByProxy(topic.mImageUrl),
                                _name = topic.mTitle,
                                text = topic.mDatetimeCreated,
                                onClick = { name -> onClickTopic(topic.copy(mTitle = name)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            val lastIndex = visibleTopics.lastIndex
            visibleTopics.forEachIndexed { index, topic ->
                TopicBannerCard(
                    model = getImageUrlByProxy(topic.mImageUrl),
                    _name = topic.mTitle,
                    text = topic.mDatetimeCreated,
                    onClick = { name -> onClickTopic(topic.copy(mTitle = name)) },
                    modifier =
                        when (index) {
                            0 -> Modifier.fillMaxWidth().padding(start = dimen10, end = dimen10)
                            lastIndex ->
                                Modifier.fillMaxWidth().padding(
                                    top = dimensionResource(baseR.dimen.base_dp15),
                                    bottom = dimen10,
                                    start = dimen10,
                                    end = dimen10,
                                )
                            else ->
                                Modifier.fillMaxWidth().padding(
                                    top = dimensionResource(baseR.dimen.base_dp15),
                                    start = dimen10,
                                    end = dimen10,
                                )
                        },
                )
            }
        }
    }
}

/** 图片加载前按站内横幅比例占位。 */
private const val TOPIC_BANNER_RATIO = 550f / 180f

@Composable
private fun rememberDisplayTitle(title: String): String {
    val convert = MangaXPreferencesConfig.mChineseConvert
    var display by remember(title, convert) { mutableStateOf(title) }
    if (convert) {
        LaunchedEffect(title, convert) {
            display = MangaXChineseConverter.convert(title)
        }
    }
    return display
}

/** 专题横幅使用加载到的图片比例，避免图床变体被固定封面比例裁切。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopicBannerCard(
    model: String,
    _name: String,
    text: String,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit,
) {
    val name = rememberDisplayTitle(_name)
    val context = LocalContext.current
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    Column(modifier = modifier) {
        // 图床返回的尺寸可能不同，换图时先恢复占位比例。
        var bannerRatio by remember(model) { mutableStateOf(TOPIC_BANNER_RATIO) }
        val imageRequest =
            remember(context, model) {
                ImageRequest
                    .Builder(context)
                    .data(model)
                    .allowHardware(false)
                    .build()
            }
        AsyncImage(
            model = imageRequest,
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(bannerRatio)
                    // 专题卡在宽屏上按比例会非常高，限个高度让版面更紧凑
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.30f).dp)
                    .clip(RoundedCornerShape(dimen10))
                    .border(
                        width = dimensionResource(baseR.dimen.base_dp1),
                        color = Color(ContextCompat.getColor(context, mangaR.color.mangax_grey_400_40)),
                        shape = RoundedCornerShape(dimen10),
                    ).combinedClickable(
                        onClick = { onClick(name) },
                        onLongClick = null,
                    ),
        )
        // 原生 TextView 不在 Compose 文字系统里，LayoutInflater 的字体钩子也抓不到 new 出来的实例：
        // 订阅字体状态，换字体后本组件重组，下面的 update 才会把新的 Typeface 重新写进去
        val fontSelectedId by MangaXFontRepository.state.collectAsStateWithLifecycle()
        val titleTypeface = remember(fontSelectedId) { MangaXFontProvider.viewTypeface(context, bold = false) }
        AndroidView(
            modifier =
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            factory = { ctx ->
                TextView(ctx).apply {
                    maxLines = 2
                    minLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    textSize = ctx.px2sp(ctx.resources.getDimension(baseR.dimen.base_sp12))
                    typeface = titleTypeface
                }
            },
            update = {
                it.text = name
                it.typeface = titleTypeface
            },
        )
        Text(
            text = text,
            fontSize = dimen10.value.sp,
            // 显式传 style 时 LocalTextStyle 不参与合并，字体族必须自己补：
            // 不补的话卡片下方的观看数（300.4W）永远走系统字体，主页看着就是「没换字体」
            style =
                TextStyle(
                    fontWeight = FontWeight.Bold,
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                ),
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
    val name = rememberDisplayTitle(_name)
    val context = LocalContext.current
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    var progressVisibility by remember(model) { mutableStateOf(true) }
    var progressPercentage by remember(model) { mutableIntStateOf(0) }
    DisposableEffect(model) {
        val listener =
            MangaXProgressFactory.createProgressListener(model) { _, _, percentage, _, _ ->
                progressPercentage = percentage
            }
        onDispose { listener.removeProgressListener().remove() }
    }
    val imageRequest =
        remember(context, model) {
            ImageRequest
                .Builder(context)
                .data(model)
                .allowHardware(false)
                .build()
        }
    Column(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(dimen10))
                    .border(
                        width = dimensionResource(baseR.dimen.base_dp1),
                        color = Color(ContextCompat.getColor(context, mangaR.color.mangax_grey_400_40)),
                        shape = RoundedCornerShape(dimen10),
                    ).combinedClickable(
                        onClick = onClick,
                        onLongClick = null,
                    ),
        ) {
            AsyncImage(
                model = imageRequest,
                imageLoader = app.imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceContainerHighest),
                // 内缩半个描边宽度，避免 1dp 边框压住封面边缘
                modifier =
                    Modifier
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
                },
            )
            if (progressVisibility) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                )
                Text(
                    text = MangaXProgressFactory.formateProgress(progressPercentage),
                    modifier = Modifier.align(Alignment.Center),
                    fontSize = dimen10.value.sp,
                )
            }
        }
        // 同上：原生 TextView 要自己带字体族，并且靠字体重组把新 Typeface 写进去
        val fontSelectedId by MangaXFontRepository.state.collectAsStateWithLifecycle()
        val titleTypeface = remember(fontSelectedId) { MangaXFontProvider.viewTypeface(context, bold = false) }
        AndroidView(
            modifier =
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            factory = { context ->
                TextView(context).apply {
                    maxLines = 2
                    minLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    textSize = context.px2sp(context.resources.getDimension(baseR.dimen.base_sp12))
                    typeface = titleTypeface
                }
            },
            update = {
                it.text = name
                it.typeface = titleTypeface
            },
        )
        Text(
            text = text,
            fontSize = dimen10.value.sp,
            // 显式传 style 时 LocalTextStyle 不参与合并，字体族必须自己补：
            // 不补的话卡片下方的观看数（300.4W）永远走系统字体，主页看着就是「没换字体」
            style =
                TextStyle(
                    fontWeight = FontWeight.Bold,
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                ),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            minLines = 1,
        )
    }
}

/**
 * 分区标题：只作标识，不可点击。
 * 字号与顶栏标题一致；左边距与页面内容对齐（与推荐横滑、专题网格的横向留白相同）。
 */
@Composable
fun HomeSectionTitle(text: String) {
    val dimen10 = dimensionResource(baseR.dimen.base_dp10)
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .fillMaxWidth()
                // 上下留白同值：标题与上方内容、下方内容的间距保持一致
                .padding(
                    start = dimen10,
                    end = dimen10,
                    top = dimensionResource(baseR.dimen.base_dp10),
                    bottom = dimensionResource(baseR.dimen.base_dp10),
                ),
    )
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
    // 描边是 TextMeasurer 单独画的一遍，同样不继承 LocalTextStyle：
    // 不补字体族，描边与填充就是两款字的字形，自定义字体下会错位发虚
    val stokeStyle =
        if (outlineStokeTextStyle.fontFamily == null) {
            outlineStokeTextStyle.copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily)
        } else {
            outlineStokeTextStyle
        }
    // 填充那一遍由 Text 自己画，同样不吃 LocalTextStyle（style 传了显式值）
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
            modifier.drawBehind {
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

/** 首页推荐最多露出的张数，更长的内容去「更多」页看 */
private const val HOME_REC_LIMIT = 24
