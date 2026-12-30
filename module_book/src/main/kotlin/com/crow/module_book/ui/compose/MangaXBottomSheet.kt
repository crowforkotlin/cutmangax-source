package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.base.tools.extensions.WindowSizeClass

internal enum class BottomSheetSize {
    Content,
    Fixed,
    Full,
}

private const val READER_HEIGHT_FRACTION = 0.6f

internal fun bottomSheetHeight(
    available: Dp,
    size: BottomSheetSize,
): Dp =
    when (size) {
        BottomSheetSize.Full -> available
        BottomSheetSize.Content, BottomSheetSize.Fixed ->
            // 矮窗口保留更多空间，避免标题和输入框挤占列表。
            (WindowSizeClass.HEIGHT_MEDIUM.dp * READER_HEIGHT_FRACTION)
                .coerceAtMost(available)
                .coerceAtLeast(available * READER_HEIGHT_FRACTION)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaXBottomSheet(
    onDismiss: () -> Unit,
    size: BottomSheetSize = BottomSheetSize.Content,
    transparentScrim: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = if (transparentScrim) Color.Transparent else BottomSheetDefaults.ScrimColor,
    ) {
        // 使用弹层实际可用空间，避免横屏和键盘改变窗口时仍按屏幕尺寸计算。
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val height = bottomSheetHeight(maxHeight, size)
            val sizing =
                when (size) {
                    BottomSheetSize.Content -> Modifier.heightIn(max = height)
                    BottomSheetSize.Fixed -> Modifier.height(height)
                    BottomSheetSize.Full -> Modifier.fillMaxHeight()
                }
            Column(Modifier.fillMaxWidth().then(sizing)) {
                content()
            }
        }
    }
}
