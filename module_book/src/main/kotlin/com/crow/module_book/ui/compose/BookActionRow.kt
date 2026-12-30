package com.crow.module_book.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 操作按钮行的显示内容。
 *
 * 收藏状态原来是按钮上的 `tag`（null = 未收藏），再加一个 `setIconResource` 换图标；
 * 改成状态后，"已收藏"这件事只有一个来源，图标与点击语义不会各说各话。
 */
data class BookActionState(
    val isCollected: Boolean = false,
    /** 小说页没有评论入口（服务端已关闭该功能），漫画页才有 */
    val showComment: Boolean = false,
    /**
     * 已读到的章节名；null 表示没看过。
     *
     * 取值优先级：本地数据库（阅读器按作品 uuid 写入）> 服务端浏览历史。
     * 本地有记录时服务端回包整体让位，这样按钮文案和点下去实际进入的章节一致
     * （点「继续阅读」走的是同一个本地记录）。
     */
    val readChapter: String? = null,
)

/**
 * 详情页操作行（Compose 版），对应原来的 `linear_button`。
 *
 * 布局：收藏 / 下载 / 评论收成紧凑的纯图标按钮排在左边，
 * 右边放一个整块的主按钮「开始阅读」——主操作要一眼看到，辅助操作不该和它抢宽度。
 *
 * 图标用 `onSurfaceVariant`（深浅主题各自的黑白色），不用主题强调色：
 * 这一行是"工具"，不是品牌表达，跟着主题色走会跟封面和书名打架。
 * 唯一例外是已收藏的实心红心——那是状态反馈，红心是它的固定语义。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookActionRow(
    state: BookActionState,
    onCollect: () -> Unit,
    onDownload: () -> Unit,
    onComment: () -> Unit,
    onReadNow: () -> Unit,
    modifier: Modifier = Modifier,
    /** 详情页字号倍率，见 BookCoverCard 的同名参数 */
    fontScale: Float = 1f,
) {
    val readLabel =
        state.readChapter?.let { uiString(UiR.string.base_ui_continue_title, readingLabel(it)) }
            ?: stringResource(R.string.book_read_now)
    Layout(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        content = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactAction(onClick = onDownload, contentDescription = stringResource(R.string.book_download)) {
                    ActionIcon(mangaR.drawable.base_ic_download_24dp)
                }
                if (state.showComment) {
                    CompactAction(onClick = onComment, contentDescription = stringResource(R.string.book_comment)) {
                        ActionIcon(R.drawable.book_comment_24dp)
                    }
                }
                val collectLabel =
                    stringResource(
                        if (state.isCollected) R.string.book_reader_remove_from_shelf else R.string.book_comic_add_to_bookshelf,
                    )
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .toggleable(value = state.isCollected, role = Role.Button, onValueChange = { onCollect() })
                            .semantics { contentDescription = collectLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.size(ACTION_HEIGHT).background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.isCollected) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp20)),
                        )
                    }
                }
            }
            Button(
                onClick = onReadNow,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.heightIn(min = ACTION_HEIGHT),
            ) {
                Text(
                    text = readLabel,
                    fontSize = detailScreenMatchedSp(baseR.dimen.base_sp13),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val actions = measurables[0].measure(loose)
        val read = measurables[1]
        val available = constraints.maxWidth.takeIf { constraints.hasBoundedWidth }
        val preferredReadWidth = if (available == null) 0 else read.maxIntrinsicWidth(Constraints.Infinity)
        val stacked = shouldStackBookActions(available, actions.width, preferredReadWidth, gap)
        val readConstraints =
            if (available == null) {
                loose
            } else {
                val width = if (stacked) available else (available - actions.width - gap).coerceAtLeast(0)
                loose.copy(minWidth = width, maxWidth = width)
            }
        val readPlaceable = read.measure(readConstraints)
        val width = available ?: maxOf(constraints.minWidth, actions.width + gap + readPlaceable.width)
        val height =
            if (stacked) {
                actions.height + gap + readPlaceable.height
            } else {
                maxOf(actions.height, readPlaceable.height)
            }
        layout(width, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            actions.placeRelative(0, if (stacked) 0 else (height - actions.height) / 2)
            readPlaceable.placeRelative(
                if (stacked) 0 else actions.width + gap,
                if (stacked) actions.height + gap else (height - readPlaceable.height) / 2,
            )
        }
    }
}

internal fun shouldStackBookActions(
    availableWidth: Int?,
    actionsWidth: Int,
    readWidth: Int,
    gap: Int,
): Boolean = availableWidth != null && actionsWidth.toLong() + readWidth + gap > availableWidth

/** 操作行里主按钮与圆形按钮的统一高度（40dp = Material3 按钮默认最小高度） */
private val ACTION_HEIGHT = 40.dp

/** 图标保留原尺寸，触控区满足最小触控尺寸。 */
@Composable
private fun CompactAction(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier =
            Modifier
                .size(48.dp)
                .semantics { this.contentDescription = contentDescription },
    ) {
        content()
    }
}

/** 用矢量图资源画的操作图标，统一黑白默认色与尺寸 */
@Composable
private fun ActionIcon(painterId: Int) {
    Icon(
        painter = painterResource(painterId),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp20)),
    )
}
