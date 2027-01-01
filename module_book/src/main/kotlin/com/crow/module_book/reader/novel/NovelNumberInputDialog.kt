package com.crow.module_book.reader.novel

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.crow.module_book.R

/** 输入只在确认时写入设置，取消时保留原值。 */
internal fun novelNumberInRange(
    text: String,
    range: IntRange,
): Int? =
    text
        .trim()
        .takeIf { it.isNotEmpty() && it.all { char -> char in '0'..'9' } }
        ?.toIntOrNull()
        ?.takeIf { it in range }

@Composable
internal fun NovelNumberInputDialog(
    title: String,
    label: String,
    initialValue: Int,
    range: IntRange,
    confirmLabel: String,
    confirmEnabled: Boolean = true,
    hint: String? = null,
    resetValue: Int? = null,
    unavailableMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var input by remember(initialValue) { mutableStateOf(initialValue.toString()) }
    val value = novelNumberInRange(input, range)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 10) input = it },
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = value == null,
                    supportingText = {
                        Text(stringResource(R.string.book_novel_number_range, range.first, range.last))
                    },
                )
                if (resetValue != null) {
                    TextButton(onClick = { input = resetValue.toString() }) {
                        Text(stringResource(R.string.book_novel_number_reset))
                    }
                }
                if (hint != null) Text(hint)
                if (unavailableMessage != null) Text(unavailableMessage)
            }
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onConfirm) }, enabled = value != null && confirmEnabled) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(com.crow.base.R.string.base_action_cancel)) }
        },
    )
}
