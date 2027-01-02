package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.SettingDivider
import com.crow.module_book.model.entity.BookType
import com.crow.module_main.R
import com.crow.module_main.backup.ConflictChoice
import com.crow.module_main.backup.DisplayProgress
import com.crow.module_main.backup.ProgressConflictPolicy
import com.crow.module_main.backup.ProgressConflictPreview
import com.crow.module_main.backup.ProgressKind
import java.text.DateFormat
import java.util.Date

private fun ProgressKind.labelRes(): Int =
    when (this) {
        ProgressKind.CHAPTER -> R.string.progress_conflict_chapter
        ProgressKind.COMIC_PAGE -> R.string.progress_conflict_page
        ProgressKind.NOVEL_POSITION -> R.string.progress_conflict_novel
    }

private fun ConflictChoice.labelRes(): Int =
    when (this) {
        ConflictChoice.NEWEST -> R.string.progress_conflict_newest
        ConflictChoice.LOCAL -> R.string.progress_conflict_local
        ConflictChoice.BACKUP -> R.string.progress_conflict_backup
    }

@Composable
private fun DisplayProgress.description(): String =
    when (this) {
        is DisplayProgress.Chapter -> name
        is DisplayProgress.Page -> stringResource(R.string.progress_conflict_page_position, page)
        is DisplayProgress.Novel -> {
            val chapter = stringResource(R.string.progress_conflict_chapter_position, chapterIndex.toLong() + 1L)
            when {
                atEnd -> stringResource(R.string.progress_conflict_chapter_end, chapter)
                paragraph != null && character != null ->
                    stringResource(R.string.progress_conflict_paragraph, chapter, paragraph.toLong() + 1L, character)
                else -> chapter
            }
        }
    }

@Composable
private fun ChoiceButton(
    choice: ConflictChoice,
    allowInherit: Boolean,
    enabled: Boolean,
    overridden: Boolean = false,
    onChoose: (ConflictChoice?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        TextButton(enabled = enabled, onClick = { expanded = true }) {
            val mark = if (overridden) " •" else ""
            Text("${stringResource(choice.labelRes())}$mark")
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (allowInherit) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.progress_conflict_inherit)) },
                    onClick = {
                        expanded = false
                        onChoose(null)
                    },
                )
            }
            for (option in ConflictChoice.values()) {
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes())) },
                    onClick = {
                        expanded = false
                        onChoose(option)
                    },
                )
            }
        }
    }
}

@Composable
internal fun ProgressConflictControls(
    preview: ProgressConflictPreview,
    policy: ProgressConflictPolicy,
    enabled: Boolean,
    onPolicyChange: (ProgressConflictPolicy) -> Unit,
) {
    val conflicts = preview.entries
    var details by remember(preview) { mutableStateOf(false) }
    var page by remember(preview) { mutableStateOf(0) }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    fun time(value: Long): String = if (value > 0L) dateFormat.format(Date(value)) else ""
    Text(
        stringResource(R.string.progress_conflict_total, conflicts.size),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        stringResource(R.string.progress_conflict_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (conflicts.isEmpty()) return
    val counts = preview.counts
    for (kind in ProgressKind.values()) {
        val count = counts[kind] ?: continue
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 280.dp
            val title: @Composable () -> Unit = {
                Text(
                    "${stringResource(kind.labelRes())} · $count",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            val selector: @Composable () -> Unit = {
                ChoiceButton(
                    if (policy.onlyMissing) ConflictChoice.LOCAL else policy.categories[kind] ?: policy.default,
                    false,
                    enabled && !policy.onlyMissing,
                ) { choice ->
                    if (choice != null) onPolicyChange(policy.copy(categories = policy.categories + (kind to choice)))
                }
            }
            if (stacked) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    Column(Modifier.fillMaxWidth()) { title() }
                    selector()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { title() }
                    selector()
                }
            }
        }
    }
    TextButton(enabled = enabled, onClick = { details = !details }) {
        Text(stringResource(R.string.progress_conflict_details))
    }
    if (details) {
        val pageSize = 8
        val pages = (conflicts.size - 1) / pageSize + 1
        val start = page * pageSize
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (index in start until minOf(start + pageSize, conflicts.size)) {
                val entry = conflicts[index]
                if (index > start) SettingDivider(horizontalPadding = 0.dp)
                val account = entry.key.account.ifBlank { stringResource(R.string.progress_conflict_guest) }
                val bookType =
                    if (entry.key.kind == ProgressKind.CHAPTER) {
                        when (entry.key.detail.toIntOrNull()) {
                            BookType.COMIC -> stringResource(R.string.progress_conflict_comic)
                            BookType.NOVEL -> stringResource(R.string.progress_conflict_novel_type)
                            else -> ""
                        }
                    } else {
                        ""
                    }
                Text(
                    listOf(
                        entry.label.take(80),
                        account.take(48),
                        bookType.ifEmpty { stringResource(entry.key.kind.labelRes()) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val unknown = stringResource(R.string.progress_conflict_unknown_time)
                Text(
                    stringResource(
                        R.string.progress_conflict_local_detail,
                        entry.localPosition.description(),
                        time(entry.localTime).ifEmpty { unknown },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(
                        R.string.progress_conflict_backup_detail,
                        entry.backupPosition.description(),
                        time(entry.backupTime).ifEmpty { unknown },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    ChoiceButton(
                        policy.choice(entry.key),
                        true,
                        enabled && !policy.onlyMissing,
                        !policy.onlyMissing && entry.key in policy.exceptions,
                    ) { choice ->
                        val exceptions =
                            if (choice == null) policy.exceptions - entry.key else policy.exceptions + (entry.key to choice)
                        onPolicyChange(policy.copy(exceptions = exceptions))
                    }
                }
            }
            if (pages > 1) {
                Text(stringResource(R.string.progress_conflict_page_number, page + 1, pages))
                Row {
                    TextButton(enabled = enabled && page > 0, onClick = { page-- }) {
                        Text(stringResource(R.string.progress_conflict_previous))
                    }
                    TextButton(enabled = enabled && page + 1 < pages, onClick = { page++ }) {
                        Text(stringResource(R.string.progress_conflict_next))
                    }
                }
            }
        }
    }
}
