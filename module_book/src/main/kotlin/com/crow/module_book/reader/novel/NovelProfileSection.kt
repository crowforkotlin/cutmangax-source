@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import com.crow.module_book.reader.chrome.ReaderGroupTitle

private enum class ProfileDialog { MANAGE, SAVE, OVERWRITE, UPDATE, DELETE }

@Composable
internal fun NovelProfileSection(
    current: NovelReadingStyle,
    onApply: (NovelReadingStyle) -> Unit,
) {
    val context = LocalContext.current
    var profiles by remember { mutableStateOf(NovelReadingProfiles.load()) }
    var dialog by remember { mutableStateOf<ProfileDialog?>(null) }
    var name by remember { mutableStateOf("") }
    var invalidInput by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val listScroll = rememberScrollState()

    fun persist(updated: List<NovelReadingProfile>): Boolean {
        if (!NovelReadingProfiles.save(updated)) {
            message = context.getString(R.string.novel_profiles_failed)
            return false
        }
        profiles = updated
        message = null
        return true
    }

    ReaderGroupTitle(stringResource(R.string.novel_profiles_title))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NovelPreset.entries.forEach { preset ->
            val label =
                when (preset) {
                    NovelPreset.DAY -> R.string.novel_profiles_day
                    NovelPreset.NIGHT -> R.string.novel_profiles_night
                    NovelPreset.EYE_CARE -> R.string.novel_profiles_eye
                }
            FilterChip(
                selected = current.withPreset(preset) == current,
                onClick = {
                    onApply(current.withPreset(preset))
                    message = null
                },
                label = { Text(stringResource(label)) },
            )
        }
        TextButton(onClick = {
            message = null
            dialog = ProfileDialog.MANAGE
        }) { Text(stringResource(R.string.novel_profiles_manage)) }
    }
    when (dialog) {
        ProfileDialog.MANAGE ->
            AlertDialog(
                onDismissRequest = {
                    message = null
                    dialog = null
                },
                title = { Text(stringResource(R.string.novel_profiles_manage)) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(listScroll),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (profiles.isEmpty()) Text(stringResource(R.string.novel_profiles_empty))
                        profiles.forEach { profile ->
                            ProfileRow(
                                profile = profile,
                                selected = profile.style == current,
                                onApply = {
                                    message = null
                                    onApply(profile.style)
                                    dialog = null
                                },
                                onUpdate = {
                                    target = profile.name
                                    message = null
                                    dialog = ProfileDialog.UPDATE
                                },
                                onDelete = {
                                    target = profile.name
                                    message = null
                                    dialog = ProfileDialog.DELETE
                                },
                            )
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.novel_profiles_close)) } },
                confirmButton = {
                    TextButton(onClick = {
                        name = ""
                        invalidInput = false
                        message = null
                        dialog = ProfileDialog.SAVE
                    }) { Text(stringResource(R.string.novel_profiles_save)) }
                },
            )
        ProfileDialog.SAVE ->
            AlertDialog(
                onDismissRequest = {
                    message = null
                    dialog = ProfileDialog.MANAGE
                },
                title = { Text(stringResource(R.string.novel_profiles_save)) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                if (it.length <= NovelReadingProfiles.MAX_NAME_LENGTH && it.none(Char::isISOControl)) {
                                    name = it
                                    invalidInput = false
                                    message = null
                                } else {
                                    invalidInput = true
                                    message = context.getString(R.string.novel_profiles_invalid)
                                }
                            },
                            label = { Text(stringResource(R.string.novel_profiles_name)) },
                            singleLine = true,
                            isError = message != null,
                        )
                        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        message = null
                        dialog = ProfileDialog.MANAGE
                    }) { Text(stringResource(R.string.novel_profiles_cancel)) }
                },
                confirmButton = {
                    TextButton(enabled = !invalidInput, onClick = {
                        val trimmed = name.trim()
                        when {
                            trimmed.isEmpty() || name.any { it.isISOControl() } || trimmed.length > NovelReadingProfiles.MAX_NAME_LENGTH ->
                                message = context.getString(R.string.novel_profiles_invalid)
                            profiles.any { it.name == trimmed } -> {
                                target = trimmed
                                message = null
                                dialog = ProfileDialog.OVERWRITE
                            }
                            profiles.size >= NovelReadingProfiles.MAX_COUNT ->
                                message = context.getString(R.string.novel_profiles_full)
                            else -> if (persist(profiles + NovelReadingProfile(trimmed, current))) dialog = ProfileDialog.MANAGE
                        }
                    }) { Text(stringResource(R.string.novel_profiles_save_short)) }
                },
            )
        ProfileDialog.OVERWRITE, ProfileDialog.UPDATE, ProfileDialog.DELETE -> {
            val overwrite = dialog != ProfileDialog.DELETE
            val fromSave = dialog == ProfileDialog.OVERWRITE
            AlertDialog(
                onDismissRequest = {
                    message = null
                    dialog = if (fromSave) ProfileDialog.SAVE else ProfileDialog.MANAGE
                },
                title = {
                    Text(
                        stringResource(if (overwrite) R.string.novel_profiles_overwrite else R.string.novel_profiles_delete_title),
                    )
                },
                text = {
                    Column {
                        Text(
                            stringResource(
                                if (overwrite) R.string.novel_profiles_overwrite_confirm else R.string.novel_profiles_delete_confirm,
                                target,
                            ),
                        )
                        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        message = null
                        dialog = if (fromSave) ProfileDialog.SAVE else ProfileDialog.MANAGE
                    }) {
                        Text(stringResource(R.string.novel_profiles_cancel))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val updated =
                            if (overwrite) {
                                profiles.map { if (it.name == target) NovelReadingProfile(target, current) else it }
                            } else {
                                profiles.filterNot { it.name == target }
                            }
                        if (persist(updated)) dialog = ProfileDialog.MANAGE
                    }) { Text(stringResource(R.string.novel_profiles_confirm)) }
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun ProfileRow(
    profile: NovelReadingProfile,
    selected: Boolean,
    onApply: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        onClick = onApply,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.novel_profiles_selected))
            }
            Text(
                profile.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.novel_profiles_more, profile.name))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.novel_profiles_update)) },
                        onClick = {
                            expanded = false
                            onUpdate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.novel_profiles_delete_title)) },
                        onClick = {
                            expanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
