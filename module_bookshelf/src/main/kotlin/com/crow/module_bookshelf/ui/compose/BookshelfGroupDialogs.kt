package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.module_bookshelf.R

@Composable
internal fun BookshelfGroupSelector(
    groups: BookshelfGroups,
    selection: BookshelfGroupSelection,
    onSelect: (BookshelfGroupSelection) -> Unit,
    onManage: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val active = selection != BookshelfGroupSelection.All
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier =
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = stringResource(R.string.bookshelf_groups_title),
                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            fun select(value: BookshelfGroupSelection) {
                expanded = false
                onSelect(value)
            }
            val options =
                listOf(
                    BookshelfGroupSelection.All to stringResource(R.string.bookshelf_groups_all),
                    BookshelfGroupSelection.Ungrouped to stringResource(R.string.bookshelf_groups_ungrouped),
                ) + groups.groups.map { BookshelfGroupSelection.Group(it.id) to it.name }
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = value == selection },
                    text = { Text(label, fontWeight = if (value == selection) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { select(value) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.bookshelf_groups_manage)) },
                onClick = {
                    expanded = false
                    onManage()
                },
            )
        }
    }
}

@Composable
internal fun BookshelfGroupNameDialog(
    groups: List<BookshelfGroup>,
    editing: BookshelfGroup?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember(editing?.id) { mutableStateOf(editing?.name.orEmpty()) }
    val trimmed = name.trim()
    val duplicate = groups.any { it.id != editing?.id && it.name.equals(trimmed, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (editing == null) R.string.bookshelf_groups_create else R.string.bookshelf_groups_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.bookshelf_groups_name)) },
                isError = duplicate,
                supportingText = { if (duplicate) Text(stringResource(R.string.bookshelf_groups_duplicate)) },
            )
        },
        confirmButton = {
            TextButton(enabled = trimmed.isNotEmpty() && !duplicate, onClick = { onSave(trimmed) }) {
                Text(stringResource(R.string.bookshelf_groups_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.bookshelf_groups_cancel)) } },
    )
}

@Composable
internal fun BookshelfGroupPicker(
    groups: List<BookshelfGroup>,
    currentGroupId: String?,
    onDismiss: () -> Unit,
    onAssign: (String?) -> Unit,
    onCreateAndAssign: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookshelf_groups_assign)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(onClick = { onAssign(null) }) {
                    Text(stringResource(R.string.bookshelf_groups_remove))
                }
                groups.forEach { group ->
                    TextButton(
                        modifier = Modifier.fillMaxWidth().semantics { selected = group.id == currentGroupId },
                        onClick = { onAssign(group.id) },
                    ) {
                        Text(group.name, fontWeight = if (group.id == currentGroupId) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                TextButton(onClick = { creating = true }) { Text(stringResource(R.string.bookshelf_groups_create)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.bookshelf_groups_cancel)) } },
    )
    if (creating) {
        BookshelfGroupNameDialog(groups, null, { creating = false }) {
            creating = false
            onCreateAndAssign(it)
        }
    }
}

@Composable
internal fun BookshelfGroupManager(
    groups: List<BookshelfGroup>,
    onDismiss: () -> Unit,
    onChange: (BookshelfGroupChange) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BookshelfGroup?>(null) }
    var deleting by remember { mutableStateOf<BookshelfGroup?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookshelf_groups_manage)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                groups.forEach { group ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(group.name, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { editing = group }) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.bookshelf_groups_rename))
                        }
                        IconButton(onClick = { deleting = group }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.bookshelf_groups_delete))
                        }
                    }
                }
                TextButton(onClick = { creating = true }) { Text(stringResource(R.string.bookshelf_groups_create)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.bookshelf_groups_done)) } },
    )
    if (creating || editing != null) {
        val group = editing
        BookshelfGroupNameDialog(groups, group, {
            creating = false
            editing = null
        }) { name ->
            onChange(if (group == null) BookshelfGroupChange.Create(name) else BookshelfGroupChange.Rename(group.id, name))
            creating = false
            editing = null
        }
    }
    deleting?.let { group ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.bookshelf_groups_delete)) },
            text = { Text(stringResource(R.string.bookshelf_groups_delete_confirm, group.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(BookshelfGroupChange.Delete(group.id))
                    deleting = null
                }) {
                    Text(stringResource(R.string.bookshelf_groups_delete))
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.bookshelf_groups_cancel)) } },
        )
    }
}
