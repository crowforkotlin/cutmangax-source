package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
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
 * 布局照 Animeko 详情页：收藏 / 下载 / 评论收成紧凑的纯图标按钮排在左边，
 * 右边放一个整块的主按钮「开始阅读」——主操作要一眼看到，辅助操作不该和它抢宽度。
 *
 * 图标用 `onSurfaceVariant`（深浅主题各自的黑白色），不用主题强调色：
 * 这一行是"工具"，不是品牌表达，跟着主题色走会跟封面和书名打架。
 * 唯一例外是已收藏的实心红心——那是状态反馈，红心是它的固定语义。
 */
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompactAction(onClick = onCollect, contentDescription = stringResource(R.string.book_comic_add_to_bookshelf)) {
            Icon(
                imageVector = if (state.isCollected) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = null,
                tint = if (state.isCollected) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp20)),
            )
        }

        CompactAction(onClick = onDownload, contentDescription = stringResource(R.string.book_download)) {
            ActionIcon(mangaR.drawable.base_ic_download_24dp)
        }

        if (state.showComment) {
            CompactAction(onClick = onComment, contentDescription = stringResource(R.string.book_comment)) {
                ActionIcon(R.drawable.book_comment_24dp)
            }
        }

        // 主按钮占满这一行剩下的宽度：Animeko 详情页的「开始观看」就是整块铺到底
        Button(
            onClick = onReadNow,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = state.readChapter?.let { "继续阅读 " + ellipsizeChapter(it) }
                    ?: stringResource(R.string.book_read_now),
                fontSize = detailScreenMatchedSp(baseR.dimen.base_sp13),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** 紧凑图标按钮：36dp 触摸区 + 20dp 图标，不带文字说明 */
@Composable
private fun CompactAction(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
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

/** 章节名超过 6 个字就截断：按钮宽度有限，长章节名会把整行挤变形 */
private fun ellipsizeChapter(chapter: String, limit: Int = 6): String =
    if (chapter.length <= limit) chapter else chapter.take(limit) + "..."
