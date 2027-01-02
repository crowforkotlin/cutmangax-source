package com.crow.module_book.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.textOn
import com.crow.module_book.R
import com.crow.base.R as baseR

/**
 * 章节列表条目的显示内容。
 *
 * [isRead] 是"最近读到的这一话"，不是"读过"：原实现只在当前阅读进度那一行上标强调色，
 * 其余章节即使读过也不标记，这里保持同一语义。
 */
data class ChapterItemState(
    val name: String = "",
    val time: String = "",
    val isRead: Boolean = false,
    /** 本地磁盘存在可用缓存时在时间行尾显示「已缓存」标识，便于断网前确认离线可读章节 */
    val isCached: Boolean = false,
    /** 仅最后一项画下分隔线；其余靠上分隔线分隔，与旧布局一致 */
    val showBottomDivider: Boolean = false,
)

/**
 * 章节列表条目（Compose 版），对应原来的 `book_fragment_chapter_rv.xml`。
 *
 * 条目本身没有交互以外的状态：列表仍由 RecyclerView 承载，这里只负责一行的排版，
 * 所以字号与颜色都能直接从主题取，不必再在 ViewHolder 里逐个 setTextColor。
 */
@Composable
fun ChapterItemCard(
    state: ChapterItemState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // 章节名转换统一交由同包的 readingLabel 处理：转换开关关闭时它原样返回，
    // 本条目不再自行持有状态，也不在组合期直接触发词典转换。
    val name = readingLabel(state.name)

    // 高亮语义统一使用主题主色，普通项使用正文色，与网格标题保持同一套主题配色规则
    val primaryColor = MaterialTheme.colorScheme.primary
    val titleColor =
        if (state.isRead) {
            primaryColor.textOn(MaterialTheme.colorScheme.surfaceContainerLowest)
        } else {
            MaterialTheme.colorScheme.onSurface
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // clickable 位于内边距之前，让水波纹铺满整行，而左右边距只负责缩进内容
                .then(if (onClick != null) Modifier.clickable(onClick = onClick).semantics { selected = state.isRead } else Modifier)
                // 起始边线仅绘制背景层，不参与测量，避免当前章切换时内容发生位移
                .drawBehind {
                    if (state.isRead) {
                        val markerWidth = 2.dp.toPx()
                        val markerStartX =
                            if (layoutDirection == LayoutDirection.Ltr) {
                                0f
                            } else {
                                size.width - markerWidth
                            }
                        drawRect(
                            color = primaryColor,
                            topLeft = Offset(markerStartX, 0f),
                            size = Size(markerWidth, size.height),
                        )
                    }
                }.padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = name,
            fontSize = detailScreenMatchedSp(baseR.dimen.base_sp15),
            fontWeight = FontWeight.Bold,
            color = titleColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp10)),
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = state.time,
                fontSize = detailScreenMatchedSp(baseR.dimen.base_sp14),
                fontWeight = FontWeight.Bold,
                // 时间使用次级正文色，避免半透明主色在深色及动态主题下对比度漂移
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.isCached) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.book_download_cached),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }

        if (state.showBottomDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp10)),
            )
        }
    }
}
