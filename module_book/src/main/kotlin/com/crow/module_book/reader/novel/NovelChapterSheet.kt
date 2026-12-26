@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.base.R as baseR

/**
 * 章节目录抽屉。
 *
 * 顶部显示当前卷标题，点击标题可在卷列表与章节列表之间切换，左右箭头直接翻到上一卷或下一卷；
 * 列表按需渲染并自动滚到当前卷或当前章，选中后立即回调并收起面板。
 */
@Composable
fun NovelChapterSheet(
    visible: Boolean,
    chapters: List<String>,
    volumeNames: List<String>,
    volumeIndex: Int,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onVolumePick: (Int) -> Unit,
    onPick: (Int) -> Unit,
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 固定占六成屏高：不随内容滑动改变，也不会因为拖拽意外全屏
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val chapterListState = rememberLazyListState()
    val volumeListState = rememberLazyListState()
    // 每次重新打开都回到章节列表，卷列表只在用户主动切换时出现
    var showVolumeList by remember { mutableStateOf(false) }

    val hasVolumes = volumeNames.isNotEmpty()
    val showingVolumes = showVolumeList && hasVolumes
    // 外部传入的卷下标可能越界，展示与滚动前先收敛到合法范围
    val safeVolumeIndex =
        if (hasVolumes) {
            volumeIndex.coerceIn(0, volumeNames.lastIndex)
        } else {
            0
        }
    val canGoPrev = hasVolumes && safeVolumeIndex > 0
    val canGoNext = hasVolumes && safeVolumeIndex < volumeNames.lastIndex
    val fallbackTitle = stringResource(com.crow.base.R.string.base_action_contents)
    val volumeTitle =
        volumeNames.getOrNull(safeVolumeIndex)?.takeIf { it.isNotBlank() } ?: fallbackTitle
    val prevVolumeDescription = stringResource(com.crow.module_book.R.string.book_previous_volume)
    val nextVolumeDescription = stringResource(com.crow.module_book.R.string.book_next_volume)
    val transparent = Color.Transparent

    LaunchedEffect(visible, showingVolumes, safeVolumeIndex, currentIndex, chapters.size, volumeNames.size) {
        if (!visible) return@LaunchedEffect
        if (showingVolumes) {
            // 卷列表把当前卷放在靠上的位置，前后各露几行，便于相邻翻卷
            volumeListState.scrollToItem((safeVolumeIndex - 2).coerceAtLeast(0))
        } else if (chapters.isNotEmpty()) {
            // 把当前章放在靠上的位置，前后各露几行，便于继续翻
            chapterListState.scrollToItem((currentIndex - 2).coerceAtLeast(0).coerceAtMost(chapters.lastIndex))
        }
    }

    // 与设置页一致：不遮罩、最多占六成屏高，关掉之前也能看到正文
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        // 抽屉固定高度、只有顶部手柄能拖：内容区怎么滑都不会把面板顶上去
        dragHandle = {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(dimensionResource(baseR.dimen.base_dp32)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(dimensionResource(baseR.dimen.base_dp32))
                            .height(dimensionResource(baseR.dimen.base_dp4))
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(dimensionResource(baseR.dimen.base_dp2_5)),
                            ),
                )
            }
        },
        scrimColor = transparent,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
        ) {
            // 紧凑的当前卷标题栏：左右翻卷箭头夹住可切换的卷标题
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = dimensionResource(baseR.dimen.base_dp5),
                            end = dimensionResource(baseR.dimen.base_dp5),
                            bottom = dimensionResource(baseR.dimen.base_dp5),
                        ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VolumeArrowButton(
                    pointsLeft = true,
                    enabled = canGoPrev,
                    description = prevVolumeDescription,
                    onClick = {
                        if (canGoPrev) {
                            onVolumePick(safeVolumeIndex - 1)
                            showVolumeList = false
                        }
                    },
                )
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                            .clickable(
                                enabled = hasVolumes,
                                role = Role.Button,
                                onClick = { showVolumeList = !showVolumeList },
                            ).padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp5),
                                vertical = dimensionResource(baseR.dimen.base_dp10),
                            ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = volumeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(dimensionResource(baseR.dimen.base_dp4)))
                    ToggleChevronGlyph(
                        expanded = showingVolumes,
                        tint =
                            if (hasVolumes) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            },
                    )
                }
                VolumeArrowButton(
                    pointsLeft = false,
                    enabled = canGoNext,
                    description = nextVolumeDescription,
                    onClick = {
                        if (canGoNext) {
                            onVolumePick(safeVolumeIndex + 1)
                            showVolumeList = false
                        }
                    },
                )
            }
            if (showingVolumes) {
                LazyColumn(
                    state = volumeListState,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = (screenHeight * 0.6f).dp),
                ) {
                    itemsIndexed(volumeNames) { index, title ->
                        val selected = index == safeVolumeIndex
                        SheetRow(
                            title = title,
                            trailing = "${index + 1}",
                            selected = selected,
                            onClick = {
                                onVolumePick(index)
                                showVolumeList = false
                                onDismiss()
                            },
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = chapterListState,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = (screenHeight * 0.6f).dp),
                ) {
                    itemsIndexed(chapters) { index, title ->
                        val selected = index == currentIndex
                        SheetRow(
                            title = title,
                            trailing = "${index + 1}",
                            selected = selected,
                            onClick = {
                                onPick(index)
                                onDismiss()
                            },
                        )
                    }
                }
            }
            Box(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
        }
    }
}

@Composable
private fun SheetRow(
    title: String,
    trailing: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        Color.Transparent
                    },
                ).padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp15),
                    vertical = dimensionResource(baseR.dimen.base_dp12),
                ),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = dimensionResource(baseR.dimen.base_dp5)),
        )
    }
}

@Composable
private fun VolumeArrowButton(
    pointsLeft: Boolean,
    enabled: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val tint =
        if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .width(dimensionResource(baseR.dimen.base_dp15))
                    .height(dimensionResource(baseR.dimen.base_dp15)),
        ) {
            val stroke = size.width * 0.16f
            val left = size.width * 0.3f
            val right = size.width * 0.7f
            val top = size.height * 0.2f
            val bottom = size.height * 0.8f
            val midY = size.height * 0.5f
            if (pointsLeft) {
                drawLine(tint, Offset(right, top), Offset(left, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(right, bottom), Offset(left, midY), strokeWidth = stroke, cap = StrokeCap.Round)
            } else {
                drawLine(tint, Offset(left, top), Offset(right, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(left, bottom), Offset(right, midY), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ToggleChevronGlyph(
    expanded: Boolean,
    tint: Color,
) {
    // 收起时显示向下箭头提示可展开卷列表，展开后旋转为向上箭头提示可收起
    Canvas(
        modifier =
            Modifier
                .width(dimensionResource(baseR.dimen.base_dp15))
                .height(dimensionResource(baseR.dimen.base_dp15))
                .rotate(if (expanded) 180f else 0f),
    ) {
        val stroke = size.width * 0.15f
        val fromY = size.height * 0.36f
        val toY = size.height * 0.64f
        drawLine(tint, Offset(size.width * 0.22f, fromY), Offset(size.width * 0.5f, toY), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.5f, toY), Offset(size.width * 0.78f, fromY), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
