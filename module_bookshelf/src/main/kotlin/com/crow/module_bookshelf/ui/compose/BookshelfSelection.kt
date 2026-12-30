package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_bookshelf.R

internal fun <T> bookshelfSelectionKeys(
    items: Iterable<T>,
    keyOf: (T) -> String?,
): Set<String> = items.mapNotNullTo(linkedSetOf()) { keyOf(it)?.takeIf(String::isNotBlank) }

/** 选择范围由当前已加载且符合筛选条件的条目提供。 */
internal data class BookshelfSelectionState(
    val keys: Set<String> = emptySet(),
) {
    val active: Boolean get() = keys.isNotEmpty()

    fun reconcile(available: Set<String>): BookshelfSelectionState =
        if (keys.all { it in available }) this else copy(keys = keys intersect available)

    fun toggle(
        key: String?,
        available: Set<String>,
    ): BookshelfSelectionState {
        val current = reconcile(available).keys
        if (key == null || key !in available) return BookshelfSelectionState(current)
        return BookshelfSelectionState(if (key in current) current - key else current + key)
    }

    fun selectAll(available: Set<String>): BookshelfSelectionState = BookshelfSelectionState(available)

    fun invert(available: Set<String>): BookshelfSelectionState = BookshelfSelectionState(available - keys)
}

/** 选择角标位于封面起始侧，保留另一侧的更新角标。 */
@Composable
internal fun BookshelfSelectionBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(10.dp)
            .size(28.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
    }
}

/** 多选顶栏替换常规顶栏，操作收进菜单以保留列表空间。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookshelfSelectionBar(
    count: Int,
    busy: Boolean,
    canMove: Boolean,
    canRemoveFromGroup: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onMove: () -> Unit,
    onRemoveFromGroup: () -> Unit,
    onAnnotation: () -> Unit,
    canAnnotate: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            val description = stringResource(R.string.bookshelf_selection_count, count)
            Text(
                text = count.toString(),
                modifier = Modifier.semantics { contentDescription = description },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose, enabled = !busy) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.bookshelf_selection_close))
            }
        },
        actions = {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            IconButton(onClick = onAnnotation, enabled = !busy && canAnnotate) {
                Icon(
                    if (count == 1) Icons.Filled.Edit else Icons.Outlined.LocalOffer,
                    contentDescription =
                        stringResource(
                            if (count == 1) R.string.bookshelf_annotations_title else R.string.bookshelf_annotations_batch,
                        ),
                )
            }
            IconButton(onClick = onMove, enabled = !busy && canMove) {
                Icon(Icons.Filled.Folder, contentDescription = stringResource(R.string.bookshelf_selection_move))
            }
            Box {
                IconButton(onClick = { expanded = true }, enabled = !busy) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.bookshelf_selection_actions))
                }
                DropdownMenu(expanded = expanded && !busy, onDismissRequest = { expanded = false }) {
                    SelectionMenuItem(R.string.bookshelf_selection_all) {
                        expanded = false
                        onSelectAll()
                    }
                    SelectionMenuItem(R.string.bookshelf_selection_invert) {
                        expanded = false
                        onInvert()
                    }
                    if (canRemoveFromGroup) {
                        SelectionMenuItem(R.string.bookshelf_selection_ungroup) {
                            expanded = false
                            onRemoveFromGroup()
                        }
                    }
                }
            }
        },
        colors = MangaXThemeDefaults.topAppBarColors(),
        windowInsets =
            androidx.compose.foundation.layout
                .WindowInsets(0, 0, 0, 0),
    )
}

@Composable
private fun SelectionMenuItem(
    label: Int,
    onClick: () -> Unit,
) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}
