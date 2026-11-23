package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import com.crow.base.R as baseR

/**
 * 小说阅读界面。
 *
 * 正文用 [LazyColumn] 一段一个 item，而不是整章拼成一个字符串：
 * 字号/行距变化后 `LazyListState` 会保留「第一段可见的是哪一段 + 段内偏移」，
 * 于是改设置时阅读位置天然保持，不需要写任何「记录锚点再恢复」的代码。
 * 整章一个 Text 的写法做不到这点——总高度一变，滚动像素指向的文字就变了。
 *
 * 点屏幕中央切换工具栏；工具栏隐藏时不拦截触摸，正文照常滚动。
 */
@Composable
fun NovelReaderScreen(
    bookName: String,
    chapterTitle: String,
    chapterIndex: Int,
    chapterCount: Int,
    paragraphs: List<String>,
    loading: Boolean,
    fontFamily: FontFamily?,
    fontSize: Int,
    backgroundColor: Color,
    textColor: Color,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenSettings: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    var toolbarVisible by remember { mutableStateOf(true) }

    // 换章时回到段首：同一章内改设置则保持位置（listState 自己记着索引与偏移）
    LaunchedEffect(chapterIndex, chapterTitle) {
        listState.scrollToItem(0, 0)
    }

    // 已读百分比。
    //
    // 不能用「第一段可见」算：一屏能放下好几段，滑到底时第一段可见的仍然离末尾很远，
    // 于是永远到不了 100%。这里改成两段判断：
    //  - 还能往下滑 → 用「最后一段可见」的序号估算；
    //  - 已经滑不动（canScrollForward 为 false）→ 直接 100%。
    val percent by remember(paragraphs.size) {
        derivedStateOf {
            when {
                paragraphs.isEmpty() -> 0
                !listState.canScrollForward -> 100
                else -> {
                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    ((lastVisible + 1) * 100 / paragraphs.size).coerceIn(0, 100)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(backgroundColor)) {

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = dimensionResource(baseR.dimen.base_dp18),
                end = dimensionResource(baseR.dimen.base_dp18),
                top = dimensionResource(baseR.dimen.base_dp10),
                // 底部给工具栏留出高度，否则最后一段会被挡住
                bottom = dimensionResource(baseR.dimen.base_dp96),
            ),
            modifier = Modifier
                .fillMaxSize()
                // 点击中央切换工具栏。LazyColumn 只消费拖动、不消费点击，
                // 所以这个外层手势能拿到单击事件。
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val width = size.width
                        if (offset.x > width / 3f && offset.x < width * 2f / 3f) {
                            toolbarVisible = !toolbarVisible
                        }
                    }
                },
        ) {
            item(key = "title") {
                Text(
                    text = chapterTitle,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = (fontSize + 3).sp,
                        // 自定义字体往往只装了常规字重；这里强制 Bold 会让 Compose
                        // 回退到系统字体，看起来像"换了字体没反应"。有自定义字体时用常规字重。
                        fontWeight = if (fontFamily == null) FontWeight.Bold else FontWeight.Normal,
                        color = textColor,
                    ),
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp12)),
                )
            }
            itemsIndexed(paragraphs) { index, paragraph ->
                Text(
                    text = paragraph,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = fontSize.sp,
                        // 行高按 1.8 倍字号：中文正文行距太紧会挤成一团
                        lineHeight = (fontSize * 1.8f).sp,
                        color = textColor,
                        textAlign = TextAlign.Justify,
                    ),
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp12)),
                )
            }
        }

        if (loading) {
            Text(
                text = "加载中…",
                style = MaterialTheme.typography.bodyMedium,
                color = textColor.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // ===== 顶部工具栏 =====
        if (toolbarVisible) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(
                            start = dimensionResource(baseR.dimen.base_dp5),
                            end = dimensionResource(baseR.dimen.base_dp10),
                            top = dimensionResource(baseR.dimen.base_dp2_5),
                            bottom = dimensionResource(baseR.dimen.base_dp2_5),
                        ),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chapterTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(bookName)
                                if (chapterCount > 0) {
                                    append("  ·  第 ")
                                    append(chapterIndex + 1)
                                    append(" / ")
                                    append(chapterCount)
                                    append(" 章")
                                }
                                append("  ·  已读 ")
                                append(percent)
                                append("%")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // ===== 底部工具栏：上一章 / 下一章 + 设置 =====
        if (toolbarVisible) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(
                    topStart = dimensionResource(baseR.dimen.base_dp10),
                    topEnd = dimensionResource(baseR.dimen.base_dp10),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp10),
                                vertical = dimensionResource(baseR.dimen.base_dp2_5),
                            ),
                    ) {
                        TextButton(onClick = onPrev, enabled = chapterIndex > 0) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                            )
                            Text(text = "上一章", fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = onNext, enabled = chapterIndex < chapterCount - 1) {
                            Text(text = "下一章", fontWeight = FontWeight.Bold)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
                    ) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp22)),
                            )
                        }
                    }
                }
            }
        }
    }
}
