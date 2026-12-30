package com.crow.module_book.ui.helper

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.crow.module_book.R

@Composable
internal fun ReadingBreakBanner(
    visible: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(11f)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Snackbar(
            modifier = Modifier.widthIn(max = 480.dp),
            shape = MaterialTheme.shapes.small,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionOnNewLine = true,
            action = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onSnooze, modifier = Modifier.weight(1f, fill = false)) {
                        Text(stringResource(R.string.reading_break_snooze), color = MaterialTheme.colorScheme.inversePrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.reading_break_dismiss),
                            tint = MaterialTheme.colorScheme.inverseOnSurface,
                        )
                    }
                }
            },
        ) {
            Text(
                text = stringResource(R.string.book_reader_break_toast),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
