@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.crow.module_book.reader.novel

import android.app.SearchManager
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.crow.module_book.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.novelParagraphSelection(
    text: String,
    onSelect: () -> Unit,
): Modifier {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val longClickLabel = stringResource(R.string.novel_selection_long_click)
    return this
        .semantics {
            onLongClick(label = longClickLabel) {
                currentOnSelect()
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

                currentOnSelect()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NovelParagraphSelectionDialog(
    target: NovelParagraphTarget,
    onDismiss: () -> Unit,
    onBookmark: (NovelLocation, String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var field by remember(target) { mutableStateOf(TextFieldValue(target.text)) }
    val hasSelection = !field.selection.collapsed

    fun currentRange(): IntRange = novelSelectionRange(target.text, field.selection.start, field.selection.end)

    fun selectedText(): String {
        val range = currentRange()
        return target.text.substring(range.first, range.last + 1)
    }

    fun openExternal(translate: Boolean) {
        // 只在点击时截取正文，拖动手柄时不反复复制长文本。
        val range = currentRange()
        when (novelSelectionSendStatus(target.text, range)) {
            NovelSelectionSendStatus.TOO_LONG -> {
                Toast.makeText(context, R.string.novel_selection_too_long, Toast.LENGTH_SHORT).show()
                return
            }
            NovelSelectionSendStatus.EMPTY -> {
                Toast.makeText(context, R.string.novel_selection_empty, Toast.LENGTH_SHORT).show()
                return
            }
            NovelSelectionSendStatus.READY -> Unit
        }
        val selected = target.text.substring(range.first, range.last + 1)

        fun launch(intent: Intent): Boolean =
            try {
                context.startActivity(intent)
                true
            } catch (_: RuntimeException) {
                false
            }
        if (!translate) {
            if (launch(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, selected))) return
        } else {
            if (Build.VERSION.SDK_INT >= 29 &&
                launch(Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT, selected))
            ) {
                return
            }
            val process =
                Intent(Intent.ACTION_PROCESS_TEXT)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_PROCESS_TEXT, selected)
                    .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            // 先确认存在可处理文本的应用，避免出现空的系统选择器。
            val available =
                try {
                    process.resolveActivity(context.packageManager) != null
                } catch (_: RuntimeException) {
                    false
                }
            if (available &&
                launch(Intent.createChooser(process, null))
            ) {
                return
            }
        }
        Toast.makeText(context, R.string.novel_selection_action_failed, Toast.LENGTH_SHORT).show()
    }

    fun copyText(text: String) {
        scope.launch {
            try {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text)))
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Toast.makeText(context, com.crow.base.R.string.base_ui_no_clipboard, Toast.LENGTH_SHORT).show()
                return@launch
            }
            onDismiss()
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 640.dp),
        ) {
            BoxWithConstraints(modifier = Modifier.padding(20.dp)) {
                val actionMaxHeight = maxHeight * 0.4f
                Column {
                    Text(stringResource(R.string.novel_selection_title), style = MaterialTheme.typography.titleLarge)
                    Column(
                        modifier =
                            Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp),
                    ) {
                        Text(stringResource(R.string.novel_selection_hint), style = MaterialTheme.typography.bodySmall)
                        // 只读字段保留系统选择手柄和复制菜单，避免弹出输入法。
                        BasicTextField(
                            value = field,
                            onValueChange = { field = it },
                            readOnly = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.heightIn(max = actionMaxHeight).verticalScroll(rememberScrollState()),
                    ) {
                        TextButton(onClick = { copyText(target.text) }) {
                            Text(stringResource(R.string.novel_selection_copy))
                        }
                        if (hasSelection) {
                            TextButton(onClick = { copyText(selectedText()) }) {
                                Text(stringResource(R.string.novel_selection_copy_selected))
                            }
                        }
                        TextButton(onClick = { openExternal(translate = false) }) {
                            Text(stringResource(R.string.novel_selection_search))
                        }
                        TextButton(onClick = { openExternal(translate = true) }) {
                            Text(stringResource(R.string.novel_selection_translate))
                        }
                        TextButton(
                            onClick = {
                                val selected = selectedText()
                                if (selected.isBlank()) {
                                    Toast.makeText(context, R.string.novel_selection_empty, Toast.LENGTH_SHORT).show()
                                } else {
                                    onBookmark(novelSelectionLocation(target, currentRange()), selected)
                                }
                            },
                        ) {
                            Text(stringResource(R.string.novel_selection_bookmark))
                        }
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(com.crow.base.R.string.base_action_close))
                        }
                    }
                }
            }
        }
    }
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
