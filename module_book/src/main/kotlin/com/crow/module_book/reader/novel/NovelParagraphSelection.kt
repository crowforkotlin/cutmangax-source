@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.crow.module_book.reader.novel

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.crow.module_book.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.novelParagraphSelection(
    text: String,
    onSelect: (String) -> Unit,
): Modifier {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val longClickLabel = stringResource(R.string.novel_selection_long_click)
    return this
        .semantics {
            onLongClick(label = longClickLabel) {
                currentOnSelect(text)
                true
            }
        }
        // 以 text 为 key 重建监听，避免段落替换后沿用旧正文或重复保留状态机。
        .pointerInput(text) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                if (!isPointerInsideBounds(down.position, size.width, size.height)) {
                    return@awaitEachGesture
                }
                val touchSlop = viewConfiguration.touchSlop
                val startPosition = down.position
                // 等待阶段不消费事件，让短按和拖动继续交给父级点击与滚动。
                val cancelled =
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var cancel = false
                        while (!cancel) {
                            // 在 Final 阶段观察事件，才能看到祖先于 Main 阶段消费的拖动。
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val change = event.changes.singleOrNull()
                            if (change == null || change.id != down.id) {
                                cancel = true
                                continue
                            }
                            // 首个 down 允许父级在 Main 阶段接收或消费，避免误取消长按。
                            if (event.type != PointerEventType.Press && change.isConsumed) {
                                cancel = true
                                continue
                            }
                            if (!change.pressed) {
                                cancel = true
                                continue
                            }
                            val inside = isPointerInsideBounds(change.position, size.width, size.height)
                            val moved = hasMoveExceededSlop(startPosition, change.position, touchSlop)
                            if (!inside || moved) {
                                cancel = true
                            }
                        }
                        cancel
                    }
                // 超时返回 null 才表示长按成立，其余取消路径均不触发选择。
                if (cancelled == true) {
                    return@awaitEachGesture
                }

                currentOnSelect(text)
                // 只拦截该指针本次长按后的后续事件与抬手，不吞下一次点击。
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val lifted = !change.pressed
                    change.consume()
                    if (lifted) {
                        break
                    }
                }
            }
        }
}

@Composable
internal fun NovelParagraphSelectionDialog(
    text: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    AlertDialog(
        onDismissRequest = { currentOnDismiss() },
        title = {
            Text(text = stringResource(R.string.novel_selection_title))
        },
        text = {
            // 正文独立滚动，SelectionContainer 保留系统手势与局部复制能力。
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
            ) {
                SelectionContainer {
                    Text(text = text, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        try {
                            clipboard.setClipEntry(
                                ClipEntry(ClipData.newPlainText(null, text)),
                            )
                        } catch (error: Exception) {
                            // 协程取消继续传播；其余剪贴板异常保持弹窗并提示重试，避免写入异常或正文。
                            if (error is CancellationException) {
                                throw error
                            }
                            Toast
                                .makeText(
                                    context,
                                    com.crow.base.R.string.base_ui_no_clipboard,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            return@launch
                        }
                        // 仅在剪贴板写入实际完成后关闭，异常路径不触发关闭。
                        currentOnDismiss()
                    }
                },
            ) {
                Text(text = stringResource(R.string.novel_selection_copy))
            }
        },
        dismissButton = {
            TextButton(onClick = { currentOnDismiss() }) {
                Text(text = stringResource(com.crow.base.R.string.base_action_close))
            }
        },
    )
}

// 点位判断保持为纯函数，边界左闭右开，零或负尺寸直接排除。
internal fun isPointerInsideBounds(
    position: Offset,
    width: Int,
    height: Int,
): Boolean {
    if (width <= 0 || height <= 0) {
        return false
    }
    val xInBounds = position.x >= 0f && position.x < width.toFloat()
    val yInBounds = position.y >= 0f && position.y < height.toFloat()
    return xInBounds && yInBounds
}

// 用平方距离比较避免开方，恰好等于阈值仍视为未超阈。
internal fun hasMoveExceededSlop(
    start: Offset,
    current: Offset,
    touchSlop: Float,
): Boolean {
    val dx = current.x - start.x
    val dy = current.y - start.y
    return dx * dx + dy * dy > touchSlop * touchSlop
}
