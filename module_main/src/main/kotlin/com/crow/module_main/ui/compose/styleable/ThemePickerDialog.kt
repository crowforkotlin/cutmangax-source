package com.crow.module_main.ui.compose.styleable

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.crow.mangax.R as mangaR
import com.crow.module_main.R as mainR

/**
 * 主题选择弹窗（Compose 版）。
 *
 * 三个选项写的是"下次启动也生效"的偏好；切换夜间模式的动作由调用方做，
 * 因为 `AppCompatDelegate` 不属于 Compose 层。
 */
@Composable
fun ThemePickerDialog(
    visible: Boolean,
    current: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    if (!visible) return
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(mainR.string.main_settings_style_theme),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClose) {
                        Text(text = stringResource(mangaR.string.mangax_tips))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ThemeOption(
                    label = stringResource(mangaR.string.mangax_theme_system),
                    selected = current == 0,
                    onClick = { onPick(0) },
                )
                ThemeOption(
                    label = stringResource(mangaR.string.mangax_theme_light),
                    selected = current == 1,
                    onClick = { onPick(1) },
                )
                ThemeOption(
                    label = stringResource(mangaR.string.mangax_theme_dark),
                    selected = current == 2,
                    onClick = { onPick(2) },
                )
            }
        }
    }
}

@Composable
private fun ThemeOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, onClick = onClick)
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
