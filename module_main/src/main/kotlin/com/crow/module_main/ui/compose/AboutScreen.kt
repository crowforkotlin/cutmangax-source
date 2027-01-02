package com.crow.module_main.ui.compose

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.SettingsIdentityCard
import com.crow.mangax.ui.compose.SettingsInfoColumn
import com.crow.mangax.ui.compose.SettingsInfoGroup
import com.crow.module_main.R
import com.crow.module_main.model.config.ResolvedAboutGroup
import com.crow.module_main.ui.compose.settings.SettingRow
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

@Composable
internal fun AboutScreen(
    versionName: String,
    project: String,
    email: String,
    group: ResolvedAboutGroup,
    onProject: () -> Unit,
    onEmail: () -> Unit,
    onGroup: () -> Unit,
    onCopy: (String) -> Unit,
    onOpenUpdateHistory: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val copyLabel = stringResource(R.string.main_about_copy)
    SettingsInfoColumn {
        SettingsIdentityCard(
            title = stringResource(baseR.string.base_app_name),
            caption = stringResource(R.string.main_about_app_version, versionName),
            image = {
                Image(
                    painter = painterResource(mangaR.drawable.base_icon_app),
                    contentDescription = null,
                    modifier = Modifier.size(84.dp).clip(CircleShape),
                )
            },
        )
        Text(
            text = stringResource(R.string.main_about_summary),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        SettingsInfoGroup(
            first = {
                SettingRow(
                    title = stringResource(R.string.main_about_project),
                    description = project,
                    icon = Icons.Filled.Code,
                    onLongClick = { onCopy(project) },
                    onLongClickLabel = copyLabel,
                    onClick = onProject,
                )
            },
            second = {
                SettingRow(
                    title = stringResource(R.string.main_about_version_history),
                    icon = Icons.Filled.History,
                    onClick = onOpenUpdateHistory,
                )
            },
        )
        SettingsInfoGroup(
            first = {
                SettingRow(
                    title = stringResource(R.string.main_about_feedback),
                    description = email,
                    icon = Icons.Filled.Email,
                    onLongClick = { onCopy(email) },
                    onLongClickLabel = copyLabel,
                    onClick = onEmail,
                )
            },
            second = {
                SettingRow(
                    title = stringResource(R.string.main_about_community),
                    description = listOf(group.groupValue, group.groupTitle).filter { it.isNotBlank() }.joinToString("\n"),
                    icon = Icons.Filled.Groups,
                    onLongClick = { onCopy(group.groupCopyText) },
                    onLongClickLabel = copyLabel,
                    onClick = onGroup,
                )
            },
        )
        Text(
            text = stringResource(R.string.main_about_help),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}
