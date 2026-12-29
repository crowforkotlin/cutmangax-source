package com.crow.module_book.reader.bookmark

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.crow.module_book.R

/** 漫画书签抽屉：复用共享行外观与时间函数，仅替换为话名+页码展示，不构造小说数据。 */
@Composable
internal fun ComicBookmarkSheet(
    visible: Boolean,
    bookmarks: List<ComicBookmark>,
    loading: Boolean,
    loadFailed: Boolean,
    saving: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onAddCurrent: () -> Unit,
    onPick: (ComicBookmark) -> Unit,
    onDelete: (ComicBookmark) -> Unit,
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
            stringResource(
                R.string.book_comic_bookmarks_chapter_page,
                bookmark.chapterName,
                bookmark.page,
            )
        },
        itemExcerpt = { "" },
        itemCreatedAt = { bookmark -> bookmark.createdAt },
        itemDeleteLabel = { bookmark ->
            stringResource(
                R.string.book_comic_bookmarks_delete_item,
                bookmark.chapterName,
                bookmark.page,
            )
        },
    )
}
