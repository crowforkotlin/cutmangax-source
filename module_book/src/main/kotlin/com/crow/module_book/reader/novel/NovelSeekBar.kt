package com.crow.module_book.reader.novel

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import com.crow.module_book.reader.chrome.readerSeekAccessibility

/** 底部章节进度拖动条：拖动只更新本组件预览，松手且未取消时通过 [onSeek] 提交一次。 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NovelSeekBar(
    paged: Boolean,
    chapterIndex: Int,
    chapterTitle: String,
    chapterCount: Int,
    paragraphCount: Int,
    pagedDisplayState: NovelPagedDisplayState,
    chapterTitleFor: (Int) -> String,
    listState: LazyListState,
    enabled: Boolean,
    onSeek: (NovelSeekTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 单章只保留章内；章节数回到多章时重新从章内开始
    var volumeScope by remember(chapterCount <= 1) { mutableStateOf(false) }
    val effectiveScope = if (chapterCount > 1 && volumeScope) NovelSeekScope.VOLUME else NovelSeekScope.CHAPTER
    val isChapter = effectiveScope == NovelSeekScope.CHAPTER
    val pagedEntry =
        if (paged) pagedDisplayState.entry?.takeIf { it.chapterIndex == chapterIndex && it.pageCount > 0 } else null
    val pageCount = pagedEntry?.pageCount ?: 0

    // 只观察首个可见条目下标与是否可继续滚动：长段落到达章尾时也落在末停靠点
    val scrollStop by remember(listState, paragraphCount, paged) {
        derivedStateOf {
            when {
                paged || paragraphCount <= 0 || listState.layoutInfo.visibleItemsInfo.isEmpty() -> 0
                !listState.canScrollForward -> paragraphCount
                else -> listState.firstVisibleItemIndex.coerceIn(0, (paragraphCount - 1).coerceAtLeast(0))
            }
        }
    }

    val stopCount = novelSeekStopCount(effectiveScope, paged, pageCount, paragraphCount, chapterCount)
    val canSeek = enabled && stopCount > 1
    val maxStop = (stopCount - 1).coerceAtLeast(0)
    val currentStop =
        when (effectiveScope) {
            NovelSeekScope.VOLUME -> chapterIndex.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
            NovelSeekScope.CHAPTER ->
                if (paged) pagedEntry?.pageIndex?.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) ?: 0 else scrollStop
        }
    var dragValue by remember(effectiveScope, chapterIndex, paged, pageCount, paragraphCount, chapterCount, enabled) {
        mutableStateOf<Float?>(null)
    }
    val rawValue = (dragValue ?: currentStop.toFloat()).coerceIn(0f, maxStop.toFloat().coerceAtLeast(0f))
    val preview = novelSeekPreview(effectiveScope, rawValue, paged, pageCount, paragraphCount, chapterCount)

    val scopeLabel =
        stringResource(if (isChapter) R.string.book_novel_seek_scope_chapter else R.string.book_novel_seek_scope_volume)
    val previewPrimary =
        if (preview != null && !isChapter) {
            chapterTitleFor(preview.stop).ifBlank { stringResource(R.string.book_novel_seek_untitled_chapter, preview.stop + 1) }
        } else {
            chapterTitle.ifBlank { stringResource(R.string.book_novel_seek_untitled_chapter, chapterIndex + 1) }
        }
    val previewDetail =
        when {
            preview == null -> stringResource(R.string.book_novel_seek_unavailable)
            !isChapter -> stringResource(R.string.book_novel_seek_chapter_short, preview.stop + 1, preview.stopCount)
            paged -> stringResource(R.string.book_novel_seek_page_short, preview.stop + 1, preview.stopCount)
            preview.stop == 0 -> stringResource(R.string.book_novel_seek_start_short)
            else -> stringResource(R.string.book_novel_seek_paragraph_short, preview.stop, preview.stopCount - 1)
        }
    val previewPercent = if (preview == null) "" else stringResource(R.string.book_novel_seek_percent, preview.percent)
    val sliderDescription = stringResource(R.string.book_novel_seek_slider_description, scopeLabel)
    val previewState = listOf(previewPrimary, previewDetail, previewPercent).filter { it.isNotEmpty() }.joinToString(" ")

    fun submitSeek(raw: Float) {
        if (canSeek) {
            novelSeekTarget(effectiveScope, raw, chapterIndex, paged, pageCount, paragraphCount, chapterCount)
                ?.let(onSeek)
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier =
                    Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(
                            enabled = chapterCount > 1,
                            onClickLabel = stringResource(R.string.book_novel_seek_scope_switch),
                            role = Role.Button,
                            onClick = { volumeScope = !volumeScope },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                SeekLabel(
                    text = scopeLabel,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    bold = true,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                SeekLabel(previewPrimary, MaterialTheme.colorScheme.onSurface)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SeekLabel(
                        text = previewDetail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (previewPercent.isNotEmpty()) {
                        SeekLabel(text = previewPercent, color = MaterialTheme.colorScheme.primary, bold = true)
                    }
                }
            }
        }
        Slider(
            value = rawValue,
            onValueChange = { raw -> if (canSeek) dragValue = raw },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    // 仅旁路观察原始触摸取消事件，不消费事件，保证 Slider 自身手势完整
                    .motionEventSpy { event ->
                        if (event.actionMasked == MotionEvent.ACTION_CANCEL) dragValue = null
                    }.readerSeekAccessibility(
                        description = sliderDescription,
                        state = previewState,
                        current = preview?.stop ?: currentStop,
                        first = 0,
                        last = maxStop,
                        enabled = canSeek,
                        onSeek = { stop ->
                            dragValue = null
                            submitSeek(stop.toFloat())
                        },
                    ),
            enabled = canSeek,
            valueRange = if (canSeek) 0f..maxStop.toFloat() else 0f..1f,
            // 停靠点较密时隐藏刻度，避免窄屏拥挤；预览与提交仍按整数停靠点换算
            steps = 0,
            onValueChangeFinished = {
                val raw = dragValue
                dragValue = null
                if (raw != null) submitSeek(raw)
            },
        )
    }
}

/** 预览行统一使用主题小字并限制单行，长标题省略而不挤占页码与百分比。 */
@Composable
private fun SeekLabel(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
        modifier = modifier,
    )
}
