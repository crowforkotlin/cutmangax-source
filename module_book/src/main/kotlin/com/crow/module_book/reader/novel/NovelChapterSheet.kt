@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.base.R as baseR

/**
 * 章节目录抽屉。
 *
 * 一章就是一个卷，卷列表在详情页已经取到，这里只是把它摊开成可点的列表；
 * 打开时自动滚到当前章，避免在几百章里手动找。
 */
@Composable
fun NovelChapterSheet(
    visible: Boolean,
    chapters: List<String>,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 固定占六成屏高：不随内容滑动改变，也不会因为拖拽意外全屏
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val listState = rememberLazyListState()

    LaunchedEffect(visible, currentIndex) {
        if (visible && chapters.isNotEmpty()) {
            // 把当前章放在靠上的位置，前后各露几行，便于继续翻
            listState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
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
        scrimColor = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
        ) {
            Text(
                text =
                    androidx.compose.ui.res
                        .stringResource(com.crow.base.R.string.base_action_contents),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier.padding(
                        start = dimensionResource(baseR.dimen.base_dp15),
                        end = dimensionResource(baseR.dimen.base_dp15),
                        bottom = dimensionResource(baseR.dimen.base_dp5),
                    ),
            )
            LazyColumn(
                state = listState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = (screenHeight * 0.6f).dp),
            ) {
                itemsIndexed(chapters) { index, title ->
                    val selected = index == currentIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPick(index)
                                    onDismiss()
                                }.background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        androidx.compose.ui.graphics.Color.Transparent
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
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(Modifier.height(dimensionResource(baseR.dimen.base_dp10)))
        }
    }
}
