package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.module_bookshelf.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun BookshelfAnnotationDialog(
    initial: BookshelfAnnotation,
    options: List<String>,
    onDismiss: () -> Unit,
    onSave: (BookshelfAnnotation) -> Unit,
    busy: Boolean = false,
    failure: AnnotationFailure? = null,
) {
    var note by remember(initial) { mutableStateOf(initial.note) }
    var tags by remember(initial) { mutableStateOf(initial.tags) }
    var draft by remember(initial) { mutableStateOf("") }
    var confirmClear by remember(initial) { mutableStateOf(false) }
    val finalTags = remember(tags, draft) { annotationDraftTags(tags, draft) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.bookshelf_annotations_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    enabled = !busy,
                    maxLines = 5,
                    label = { Text(stringResource(R.string.bookshelf_annotations_note)) },
                    isError = note.length > ANNOTATION_NOTE_LIMIT,
                    supportingText = { Text("${note.length}/$ANNOTATION_NOTE_LIMIT") },
                    modifier = Modifier.fillMaxWidth(),
                )
                AnnotationTagPicker(tags, options, draft, { draft = it }, { tags = it }, !busy)
                AnnotationFailureMessage(failure)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = annotationEdit(note, requireNotNull(finalTags))
                    if (value.note.isEmpty() && value.tags.isEmpty() && initial != BookshelfAnnotation()) {
                        confirmClear = true
                    } else {
                        onSave(value)
                    }
                },
                enabled = !busy && finalTags != null && note.length <= ANNOTATION_NOTE_LIMIT,
            ) {
                Text(stringResource(R.string.bookshelf_annotations_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.bookshelf_annotations_cancel))
            }
        },
    )
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.bookshelf_annotations_clear_title)) },
            text = { Text(stringResource(R.string.bookshelf_annotations_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onSave(BookshelfAnnotation())
                }) { Text(stringResource(R.string.bookshelf_annotations_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.bookshelf_annotations_cancel))
                }
            },
        )
    }
}

@Composable
internal fun BookshelfActiveFilterChip(
    label: String,
    clearDescription: String,
    onClear: () -> Unit,
) {
    InputChip(
        selected = true,
        onClick = onClear,
        label = {
            Text(
                label,
                modifier = Modifier.widthIn(max = 240.dp),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        },
        trailingIcon = { Icon(Icons.Default.Close, contentDescription = clearDescription) },
    )
}

@Composable
internal fun BookshelfAnnotationBatchDialog(
    options: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>, AnnotationTagAction) -> Unit,
    busy: Boolean = false,
    failure: AnnotationFailure? = null,
) {
    var action by remember { mutableStateOf(AnnotationTagAction.ADD) }
    var tags by remember { mutableStateOf(emptyList<String>()) }
    var draft by remember { mutableStateOf("") }
    val finalTags = remember(tags, draft) { annotationDraftTags(tags, draft) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.bookshelf_annotations_batch)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = action == AnnotationTagAction.ADD,
                        enabled = !busy,
                        onClick = { action = AnnotationTagAction.ADD },
                        label = { Text(stringResource(R.string.bookshelf_annotations_add)) },
                    )
                    FilterChip(
                        selected = action == AnnotationTagAction.REMOVE,
                        enabled = !busy,
                        onClick = { action = AnnotationTagAction.REMOVE },
                        label = { Text(stringResource(R.string.bookshelf_annotations_remove)) },
                    )
                }
                AnnotationTagPicker(tags, options, draft, { draft = it }, { tags = it }, !busy)
                AnnotationFailureMessage(failure)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(requireNotNull(finalTags), action) },
                enabled =
                    !busy && finalTags?.isNotEmpty() == true &&
                        (action != AnnotationTagAction.REMOVE || draft.isBlank()),
            ) {
                Text(stringResource(R.string.bookshelf_annotations_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.bookshelf_annotations_cancel))
            }
        },
    )
}

@Composable
private fun AnnotationFailureMessage(failure: AnnotationFailure?) {
    val message =
        when {
            failure == AnnotationFailure.TAG_LIMIT -> R.string.bookshelf_annotations_full
            failure == AnnotationFailure.WRITE -> R.string.bookshelf_annotations_failed
            else -> return
        }
    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun BookshelfAnnotationFilterDialog(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val search = query.trim()
    var filtered by remember(options, search) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(options, search) {
        if (search.isNotEmpty()) {
            filtered =
                withContext(Dispatchers.Default) {
                    options.filter { it.contains(search, ignoreCase = true) }
                }
        }
    }
    val matches = if (search.isEmpty()) options else filtered
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookshelf_annotations_filter)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.bookshelf_annotations_tag_input)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { onSelect(null) }) {
                    Text(stringResource(R.string.bookshelf_annotations_all))
                }
                if (matches != null && matches.isEmpty()) {
                    Text(
                        stringResource(
                            if (search.isEmpty()) {
                                R.string.bookshelf_annotations_empty
                            } else {
                                R.string.bookshelf_annotations_no_match
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (matches != null) {
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(matches) { tag ->
                            TextButton(onClick = { onSelect(tag) }, modifier = Modifier.fillMaxWidth()) {
                                if (selected?.equals(tag, ignoreCase = true) == true) {
                                    Icon(Icons.Filled.Check, contentDescription = null)
                                }
                                Text(tag)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.bookshelf_annotations_cancel)) }
        },
    )
}

private fun annotationDraftTags(
    tags: List<String>,
    draft: String,
): List<String>? {
    val name = annotationTagName(draft)
    if (name.length > ANNOTATION_TAG_LIMIT) return null
    if (name.isNotEmpty() && tags.any { annotationTagKey(it) == annotationTagKey(name) }) return null
    val result = annotationTags(tags + draft)
    return result.takeIf { it.size <= ANNOTATION_TAG_COUNT }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnotationTagPicker(
    selected: List<String>,
    options: List<String>,
    draft: String,
    onDraft: (String) -> Unit,
    onSelected: (List<String>) -> Unit,
    enabled: Boolean,
) {
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(options, draft) {
        suggestions =
            withContext(Dispatchers.Default) {
                val search = draft.trim()
                options
                    .asSequence()
                    .filter { it.contains(search, ignoreCase = true) }
                    .take(40)
                    .toList()
            }
    }
    val selectedKeys = remember(selected) { selected.mapTo(HashSet(), ::annotationTagKey) }
    val draftKey = remember(draft) { annotationTagKey(draft) }
    val all = remember(selected, suggestions) { annotationTags(selected + suggestions) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.bookshelf_annotations_tags, selected.size, ANNOTATION_TAG_COUNT))
        OutlinedTextField(
            value = draft,
            onValueChange = onDraft,
            enabled = enabled,
            label = { Text(stringResource(R.string.bookshelf_annotations_tag_input)) },
            isError =
                annotationTagName(draft).length > ANNOTATION_TAG_LIMIT ||
                    (draft.isNotBlank() && draftKey in selectedKeys) ||
                    (selected.size >= ANNOTATION_TAG_COUNT && draft.isNotBlank() && draftKey !in selectedKeys),
            supportingText = {
                Text(
                    if (draft.isNotBlank() && draftKey in selectedKeys) {
                        stringResource(R.string.bookshelf_annotations_duplicate)
                    } else if (selected.size >= ANNOTATION_TAG_COUNT && draft.isNotBlank()) {
                        stringResource(R.string.bookshelf_annotations_full)
                    } else {
                        "${annotationTagName(draft).length}/$ANNOTATION_TAG_LIMIT"
                    },
                )
            },
            singleLine = true,
            trailingIcon = {
                if (draft.isNotEmpty()) {
                    TextButton(onClick = { onDraft("") }, enabled = enabled) {
                        Text(stringResource(R.string.bookshelf_annotations_clear))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = {
                onSelected(annotationTags(selected + draft))
                onDraft("")
            },
            enabled =
                enabled && selected.size < ANNOTATION_TAG_COUNT &&
                    annotationTagName(draft).length <= ANNOTATION_TAG_LIMIT &&
                    draftKey.isNotEmpty() && draftKey !in selectedKeys,
        ) {
            Text(stringResource(R.string.bookshelf_annotations_add))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            all.forEach { tag ->
                val key = annotationTagKey(tag)
                val checked = key in selectedKeys
                FilterChip(
                    selected = checked,
                    enabled = enabled && (checked || selected.size < ANNOTATION_TAG_COUNT),
                    onClick = {
                        onSelected(if (checked) selected.filterNot { annotationTagKey(it) == key } else selected + tag)
                        onDraft("")
                    },
                    label = { Text(tag) },
                )
            }
        }
    }
}

/** 只展示记录是否存在，避免在书卡上显示私人备注。 */
@Composable
internal fun BookshelfAnnotationHint(
    hasNote: Boolean,
    hasTags: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!hasNote && !hasTags) return
    Row(
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                .padding(horizontal = 3.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (hasNote) {
            Icon(
                Icons.Default.Edit,
                contentDescription = stringResource(R.string.bookshelf_annotations_note),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (hasTags) {
            Icon(
                Icons.Outlined.LocalOffer,
                contentDescription = stringResource(R.string.bookshelf_annotations_tag_hint),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}
