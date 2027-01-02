@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.crow.base.ui.compose.ThemeSlider
import com.crow.module_book.R
import kotlin.math.roundToInt

private val editSaver =
    listSaver<NovelBackgroundEdit, Int>(
        save = { listOf(it.zoom, it.horizontal, it.vertical, it.brightness, it.blur) },
        restore = { NovelBackgroundEdit(it[0], it[1], it[2], it[3], it[4]).normalized() },
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NovelBackgroundEditor(
    uri: String,
    dim: Int,
    initial: NovelBackgroundEdit,
    onApply: (NovelBackgroundEdit, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var edit by rememberSaveable(stateSaver = editSaver) { mutableStateOf(initial.normalized()) }
    var mask by rememberSaveable { mutableIntStateOf(dim.coerceIn(0, 80)) }
    var blurPreview by rememberSaveable { mutableIntStateOf(initial.normalized().blur) }
    val configuration = LocalConfiguration.current
    val aspect = configuration.screenWidthDp.coerceAtLeast(1).toFloat() / configuration.screenHeightDp.coerceAtLeast(1)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.novel_bg_edit_title), style = MaterialTheme.typography.titleLarge)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val availableWidth = maxWidth.coerceAtLeast(0.dp)
                    val availableHeight = maxHeight.coerceAtLeast(0.dp)
                    val wide = availableWidth >= 600.dp || (availableWidth > availableHeight && availableWidth >= 420.dp)
                    val preview: @Composable (Dp, Dp) -> Unit = { availableWidth, availableHeight ->
                        val width = minOf(availableWidth, availableHeight * aspect)
                        val height = width / aspect
                        Box(contentAlignment = Alignment.Center) {
                            NovelBackgroundImage(
                                uri = uri,
                                dim = mask,
                                edit = edit.copy(blur = blurPreview),
                                modifier = Modifier.size(width, height).clip(RoundedCornerShape(12.dp)),
                            )
                        }
                    }
                    val controls: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            EditSlider(R.string.novel_bg_zoom, edit.zoom, 100..300, "%") { edit = edit.copy(zoom = it) }
                            EditSlider(R.string.novel_bg_horizontal, edit.horizontal, -100..100) { edit = edit.copy(horizontal = it) }
                            EditSlider(R.string.novel_bg_vertical, edit.vertical, -100..100) { edit = edit.copy(vertical = it) }
                            EditSlider(R.string.novel_bg_brightness, edit.brightness, 50..150, "%") { edit = edit.copy(brightness = it) }
                            EditSlider(
                                R.string.novel_bg_blur,
                                edit.blur,
                                0..20,
                                onFinished = { blurPreview = edit.blur },
                            ) { edit = edit.copy(blur = it) }
                            EditSlider(R.string.novel_bg_mask, mask, 0..80, "%") { mask = it }
                        }
                    }
                    if (availableHeight < 160.dp || availableWidth < 220.dp) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            preview(availableWidth, 140.dp)
                            controls()
                        }
                    } else if (wide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                preview(((availableWidth - 20.dp).coerceAtLeast(0.dp)) / 2, availableHeight)
                            }
                            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            preview(availableWidth, minOf(availableHeight * 0.42f, 320.dp))
                            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                ) {
                    TextButton(onClick = {
                        edit = NovelBackgroundEdit()
                        blurPreview = 0
                        mask = 0
                    }) { Text(stringResource(R.string.novel_bg_reset)) }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.novel_bg_cancel)) }
                    TextButton(onClick = { onApply(edit.normalized(), mask) }) { Text(stringResource(R.string.novel_bg_apply)) }
                }
            }
        }
    }
}

@Composable
private fun EditSlider(
    label: Int,
    value: Int,
    range: IntRange,
    suffix: String = "",
    onFinished: () -> Unit = {},
    onChange: (Int) -> Unit,
) {
    val labelText = stringResource(label)
    val valueText = "$value$suffix"
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "$labelText  $valueText",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ThemeSlider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range)) },
            onValueChangeFinished = onFinished,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier =
                Modifier.semantics {
                    contentDescription = labelText
                    stateDescription = valueText
                },
        )
    }
}
