package com.crow.module_book.reader.novel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import com.crow.module_book.reader.bookmark.BookmarkSheet

/**
 * 小说书签抽屉：保持原有入口签名与行内容，只把通用抽屉布局、删除确认交给共享组件。
 * 列表按最新在前展示卷/章节名、短摘要与添加时间；读取失败可重试，写操作期间禁用交互。
 */
@Composable
internal fun NovelBookmarkSheet(
    visible: Boolean,
    bookmarks: List<NovelBookmark>,
    loading: Boolean,
    loadFailed: Boolean,
    saving: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onAddCurrent: () -> Unit,
    onPick: (NovelBookmark) -> Unit,
    onDelete: (NovelBookmark) -> Unit,
) {
    BookmarkSheet(
        visible = visible,
        items = bookmarks,
        loading = loading,
        loadFailed = loadFailed,
        saving = saving,
        onRetry = onRetry,
        onDismiss = onDismiss,
        onAddCurrent = onAddCurrent,
        onPick = onPick,
        onDelete = onDelete,
        itemKey = { bookmark -> bookmark.positionKey },
        itemMeta = { bookmark ->
            stringResource(R.string.book_bookmarks_volume_chapter, bookmark.volumeName, bookmark.chapterName)
        },
        itemExcerpt = { bookmark -> bookmark.excerpt },
        itemCreatedAt = { bookmark -> bookmark.createdAt },
        itemDeleteLabel = { bookmark ->
            stringResource(R.string.book_bookmarks_delete_item, bookmark.chapterName)
        },
    )
}

/** 简洁书签轮廓，避免为底部入口引入扩展图标依赖。 */
@Composable
internal fun NovelBookmarkGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val width = size.width
        val height = size.height
        val path =
            Path().apply {
                moveTo(width * 0.24f, height * 0.12f)
                lineTo(width * 0.76f, height * 0.12f)
                lineTo(width * 0.76f, height * 0.88f)
                lineTo(width * 0.5f, height * 0.68f)
                lineTo(width * 0.24f, height * 0.88f)
                close()
            }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = width * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
