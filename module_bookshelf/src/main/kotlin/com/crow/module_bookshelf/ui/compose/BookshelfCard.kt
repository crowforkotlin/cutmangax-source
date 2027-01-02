package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crow.mangax.ui.compose.card.WorkGridCover
import com.crow.mangax.ui.compose.card.WorkGridLabels
import com.crow.mangax.ui.compose.card.WorkListCard
import com.crow.mangax.ui.compose.card.workGridCoverMaxWidth
import com.crow.mangax.ui.compose.card.workGridCoverRatio
import com.crow.module_bookshelf.R
import com.crow.mangax.R as mangaR

/**
 * 书架卡片的显示内容。
 */
data class BookshelfCardUiState(
    val name: String = "",
    val time: String = "",
    val author: String = "",
    val cover: String = "",
    /** 决定是否显示角标；未登录或无需提醒时调用方直接传 false */
    val showNew: Boolean = false,
    /** 精确更新数量；null 表示数量未知，退回通用 NEW 角标 */
    val updateCount: Int? = null,
    /** 数量是否由编号差推算；仅用于展示估算语义，不改变显隐 */
    val isEstimated: Boolean = false,
    val hasNote: Boolean = false,
    val hasTags: Boolean = false,
    val readName: String = "",
    val latest: String = "",
)

/**
 * 书架卡片（Compose 版）。
 *
 * 对应原来的 `bookshelf_fragment_rv.xml`：封面卡片 + 未读角标 + 书名 + 更新时间。
 * 封面比例随展示设置变化，角标保持与实际封面宽度一致。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookshelfCard(
    state: BookshelfCardUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    grid: Boolean = true,
) {
    val longClickLabel = if (onLongClick != null) stringResource(R.string.bookshelf_selection_select) else null
    if (!grid) {
        val read = if (state.readName.isNotBlank()) stringResource(mangaR.string.mangax_read_to) + " · " + state.readName else ""
        val latest = if (state.latest.isNotBlank()) stringResource(mangaR.string.mangax_latest_chapter) + " · " + state.latest else ""
        val time = if (state.time.isNotBlank()) stringResource(mangaR.string.mangax_update_time) + " · " + state.time else ""
        val author = if (state.author.isNotBlank()) stringResource(mangaR.string.mangax_author) + " · " + state.author else ""
        WorkListCard(
            title = state.name,
            cover = state.cover,
            details = listOf(author, read, latest, time).filter { it.isNotBlank() },
            onClick = onClick,
            modifier = modifier.semantics { if (selectionMode) selected = isSelected },
            selected = isSelected,
            onLongClick = onLongClick,
            onLongClickLabel = longClickLabel,
            coverOverlay = {
                BoxWithConstraints(Modifier.matchParentSize()) {
                    BookshelfCardBadges(state, isSelected, maxWidth)
                }
            },
        )
        return
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .wrapContentWidth()
                .widthIn(max = workGridCoverMaxWidth())
                .then(modifier)
                .fillMaxWidth()
                .semantics { if (selectionMode) selected = isSelected }
                .combinedClickable(
                    onClick = onClick,
                    onLongClickLabel = longClickLabel,
                    onLongClick = onLongClick,
                ),
    ) {
        // 用 BoxWithConstraints 拿到封面的实际宽度：更新角标的所有尺寸都按
        // scale = 封面宽 / 120dp 等比缩放，而不是固定 dp/sp（否则小卡片上会显得过大）
        BoxWithConstraints(Modifier.widthIn(max = workGridCoverMaxWidth()).fillMaxWidth().aspectRatio(workGridCoverRatio())) {
            WorkGridCover(
                title = state.name,
                cover = state.cover,
                subtitle = state.time,
                modifier = Modifier.fillMaxSize(),
                titleBottomInset = if (state.hasNote || state.hasTags) 24.dp else 0.dp,
                author = state.author,
            )
            BookshelfCardBadges(state, isSelected, maxWidth)
        }
        WorkGridLabels(title = state.name, subtitle = state.time, author = state.author)
    }
}

/** 更新、备注与选中标记共用实际封面尺寸，列表和网格保持一致。 */
@Composable
private fun BoxScope.BookshelfCardBadges(
    state: BookshelfCardUiState,
    isSelected: Boolean,
    maxWidth: Dp,
) {
    val badgeScale = (maxWidth / BADGE_BASE_WIDTH).coerceIn(0.5f, 3f)
    if (state.showNew) {
        UpdateBadge(
            scale = badgeScale,
            maxWidth = (maxWidth - BADGE_EDGE_OFFSET * badgeScale).coerceAtLeast(0.dp),
            updateCount = state.updateCount,
            isEstimated = state.isEstimated,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = BADGE_EDGE_OFFSET * badgeScale,
                        end = BADGE_EDGE_OFFSET * badgeScale,
                    ),
        )
    }
    if (isSelected) BookshelfSelectionBadge(Modifier.align(Alignment.TopStart))
    if (state.hasNote || state.hasTags) {
        BookshelfAnnotationHint(state.hasNote, state.hasTags, Modifier.align(Alignment.BottomEnd).padding(4.dp))
    }
}

/**
 * 封面右上角的更新角标。
 *
 * 尺寸全部由 [scale] 决定（[scale] = 封面宽度 / 120dp），所以不同屏幕宽度、
 * 不同网格列数下角标与封面的比例保持一致；这里直接缩放 dp/sp 数值，
 * 而不是用 Modifier.scale()——后者不改变布局测量尺寸，会与相邻元素对不齐。
 *
 * 背景取主题 primary，文字与描边取 onPrimary，随深浅主题切换；不改动封面图片。
 * 文字按可用宽度收缩并限制大字放大倍数，避免窄卡片或大字号下裁掉数字。
 */
@Composable
private fun UpdateBadge(
    scale: Float,
    maxWidth: Dp,
    updateCount: Int?,
    isEstimated: Boolean,
    modifier: Modifier = Modifier,
) {
    // 文本映射与语义类型只在数量或估算标记变化时重算，降低频繁重组成本。
    val badge =
        remember(updateCount, isEstimated) {
            bookshelfUpdateBadgeContent(updateCount, isEstimated)
        }
    val description =
        when (badge.kind) {
            BookshelfUpdateBadgeKind.EXACT -> {
                val count = badge.count ?: 0
                pluralStringResource(
                    R.plurals.bookshelf_update_badge_description_exact,
                    count,
                    count,
                )
            }
            BookshelfUpdateBadgeKind.ESTIMATED -> {
                val count = badge.count ?: 0
                pluralStringResource(
                    R.plurals.bookshelf_update_badge_description_estimated,
                    count,
                    count,
                )
            }
            BookshelfUpdateBadgeKind.UNKNOWN -> {
                stringResource(R.string.bookshelf_update_badge_description_unknown)
            }
        }
    val shape = RoundedCornerShape(percent = 50)
    val systemFontScale = LocalDensity.current.fontScale.coerceAtLeast(MIN_BADGE_FONT_SCALE)
    val cappedFontScale = systemFontScale.coerceAtMost(MAX_BADGE_FONT_SCALE)
    // 先用主题字号与受限的大字倍率得到期望字号，再按三字符最坏宽度反算上限。
    val preferredFontSize = BADGE_FONT_SIZE.value * scale * cappedFontScale
    val horizontalPadding =
        minOf(BADGE_PADDING_H * scale, maxWidth * BADGE_MAX_HORIZONTAL_PADDING_RATIO)
    val textWidth = (maxWidth - horizontalPadding * 2f).coerceAtLeast(0.dp).value
    val widthBoundFontSize = textWidth / BADGE_MAX_LABEL_GLYPHS
    val effectiveFontSize =
        minOf(preferredFontSize, widthBoundFontSize).coerceAtLeast(MIN_BADGE_FONT_SIZE)
    val fontSize = (effectiveFontSize / systemFontScale).sp
    Box(
        modifier =
            modifier
                .shadow(elevation = BADGE_SHADOW * scale, shape = shape, clip = false)
                .background(color = MaterialTheme.colorScheme.primary, shape = shape)
                .border(
                    width = BADGE_BORDER * scale,
                    color = MaterialTheme.colorScheme.onPrimary,
                    shape = shape,
                ).padding(
                    horizontal = horizontalPadding,
                    vertical = BADGE_PADDING_V * scale,
                ).clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            text = badge.label,
            color = MaterialTheme.colorScheme.onPrimary,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            // 已按可用宽度计算字号上限，不省略也不裁切，确保数字完整显示。
            overflow = TextOverflow.Visible,
        )
    }
}

/** 角标基准尺寸：封面宽度 120dp 时的取值，其它尺寸都由它乘以 scale 得到 */
private val BADGE_BASE_WIDTH = 120.dp
private val BADGE_FONT_SIZE = 12.sp
private val BADGE_PADDING_H = 8.dp
private val BADGE_PADDING_V = 3.dp
private val BADGE_BORDER = 1.5.dp
private val BADGE_SHADOW = 2.dp
private val BADGE_EDGE_OFFSET = 5.dp
private const val BADGE_MAX_LABEL_GLYPHS = 3f
private const val BADGE_MAX_HORIZONTAL_PADDING_RATIO = 0.16f
private const val MIN_BADGE_FONT_SCALE = 0.01f
private const val MAX_BADGE_FONT_SCALE = 1.25f
private const val MIN_BADGE_FONT_SIZE = 1f
