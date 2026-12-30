package com.crow.module_book.reader.novel

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crow.module_book.R
import com.crow.module_book.ui.helper.NovelBackgroundStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.crow.base.R as baseR

internal class NovelBackgroundLibrary(
    private val context: Context,
    private val scope: CoroutineScope,
    initial: String,
    editorState: MutableState<Pair<String, NovelBackgroundEdit>?>,
    private val publishPath: (String) -> Unit,
    private val publishDim: (Int) -> Unit,
) {
    var active by mutableStateOf(initial)
        private set
    var paths by mutableStateOf(emptyList<String>())
        private set
    var editing by editorState
        private set
    var failure by mutableStateOf<Int?>(null)
        private set
    private var job: Job? = null

    /** 新任务等待旧任务完成清理，避免连续操作交错发布路径。 */
    private fun replace(block: suspend () -> Unit) {
        val previous = job
        previous?.cancel()
        job =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                withContext(NonCancellable) { previous?.cancelAndJoin() }
                currentCoroutineContext().ensureActive()
                failure = null
                block()
            }
    }

    private fun publish(path: String) {
        active = path
        publishPath(path)
    }

    fun refresh(path: String) {
        if (path != active) {
            active = path
            editing = null
        }
        replace {
            val result = withContext(Dispatchers.IO) { NovelBackgroundStore.recent(context, active) }
            paths = result
        }
    }

    fun close() {
        editing = null
    }

    fun import(uri: Uri) {
        editing = null
        replace {
            var pending: String? = null
            try {
                withContext(Dispatchers.IO) { pending = NovelBackgroundStore.import(context, uri) }
                val path = pending
                if (path == null) {
                    failure = R.string.novel_bg_import_failure
                    return@replace
                }
                publish(path)
                pending = null
                updateRecent(path)
            } finally {
                pending?.let { orphan ->
                    withContext(NonCancellable + Dispatchers.IO) { NovelBackgroundStore.clear(context, orphan) }
                }
            }
        }
    }

    private suspend fun updateRecent(path: String) {
        val result =
            withContext(NonCancellable + Dispatchers.IO) {
                NovelBackgroundStore.activate(context, path).also {
                    if (path in it) NovelBackgroundEdits.retain(it)
                }
            }
        currentCoroutineContext().ensureActive()
        paths = result
    }

    fun select(path: String) {
        editing = null
        replace {
            publish(path)
            updateRecent(path)
        }
    }

    fun clear() {
        editing = null
        replace {
            publish("")
            paths = withContext(Dispatchers.IO) { NovelBackgroundStore.recent(context, "") }
        }
    }

    fun remove(path: String) {
        editing = null
        replace {
            if (active == path) publish("")
            val current = active
            val result =
                withContext(NonCancellable + Dispatchers.IO) {
                    NovelBackgroundStore.clear(context, path)
                    NovelBackgroundStore.recent(context, current).also {
                        if (path !in it) NovelBackgroundEdits.remove(path)
                    }
                }
            currentCoroutineContext().ensureActive()
            paths = result
            if (path in result) failure = R.string.novel_bg_remove_failure
        }
    }

    fun edit(path: String) {
        replace {
            val value = withContext(Dispatchers.IO) { NovelBackgroundEdits.get(path) }
            if (active == path) editing = path to value
        }
    }

    fun dismissEditor() {
        editing = null
    }

    fun apply(
        path: String,
        edit: NovelBackgroundEdit,
        dim: Int,
    ) {
        editing = null
        replace {
            if (active != path) return@replace
            val saved = withContext(NonCancellable + Dispatchers.IO) { NovelBackgroundEdits.save(path, edit) }
            if (saved && active == path) {
                publishDim(dim)
            } else if (!saved) {
                failure = R.string.novel_bg_save_failure
            }
        }
    }
}

@Composable
internal fun rememberNovelBackgroundLibrary(
    visible: Boolean,
    path: String,
    onPath: (String) -> Unit,
    onDim: (Int) -> Unit,
): NovelBackgroundLibrary {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val latestPath by rememberUpdatedState(onPath)
    val latestDim by rememberUpdatedState(onDim)
    val editorState = rememberSaveable(stateSaver = editorSaver) { mutableStateOf<Pair<String, NovelBackgroundEdit>?>(null) }
    val library =
        remember(context, scope) {
            NovelBackgroundLibrary(context, scope, path, editorState, { latestPath(it) }, { latestDim(it) })
        }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(visible, path) {
        if (visible) {
            if (!initialized || library.active != path) {
                initialized = true
                library.refresh(path)
            }
        } else {
            library.close()
        }
    }
    return library
}

private val editorSaver =
    listSaver<Pair<String, NovelBackgroundEdit>?, Any>(
        save = { value ->
            if (value == null) {
                emptyList()
            } else {
                val edit = value.second
                listOf(value.first, edit.zoom, edit.horizontal, edit.vertical, edit.brightness, edit.blur)
            }
        },
        restore = {
            if (it.isEmpty()) {
                null
            } else {
                it[0] as String to
                    NovelBackgroundEdit(
                        it[1] as Int,
                        it[2] as Int,
                        it[3] as Int,
                        it[4] as Int,
                        it[5] as Int,
                    ).normalized()
            }
        },
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NovelBackgroundPanel(
    library: NovelBackgroundLibrary,
    dim: Int,
) {
    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            uri?.let(library::import)
        }
    val files =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(library::import)
        }
    var removing by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(stringResource(baseR.string.base_ui_gallery))
            }
            TextButton(onClick = { files.launch(arrayOf("image/*")) }) {
                Text(stringResource(baseR.string.base_ui_choose_file))
            }
            if (library.active.isNotEmpty()) {
                TextButton(onClick = library::clear) { Text(stringResource(baseR.string.base_action_clear)) }
            }
        }
        if (library.paths.isNotEmpty()) {
            Text(
                stringResource(R.string.novel_bg_recent),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                library.paths.forEachIndexed { index, path ->
                    val selected = library.active == path
                    val description = stringResource(R.string.novel_bg_thumbnail, index + 1)
                    val shape = RoundedCornerShape(10.dp)
                    Surface(
                        onClick = { library.select(path) },
                        modifier =
                            Modifier.size(68.dp).semantics {
                                contentDescription = description
                                this.selected = selected
                            },
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        NovelBackgroundImage(
                            uri = path,
                            dim = 0,
                            edit = NovelBackgroundEdit(),
                            modifier =
                                Modifier.clip(shape).border(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape,
                                ),
                        )
                    }
                }
            }
        }
        if (library.active in library.paths) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { library.edit(library.active) }) { Text(stringResource(R.string.novel_bg_edit_action)) }
                TextButton(onClick = { removing = library.active }) { Text(stringResource(R.string.novel_bg_remove)) }
            }
        }
        library.failure?.let { message ->
            Text(
                stringResource(message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    removing?.let { path ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.novel_bg_remove)) },
            text = { Text(stringResource(R.string.novel_bg_remove_confirm)) },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.novel_bg_cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    library.remove(path)
                }) { Text(stringResource(R.string.novel_bg_remove)) }
            },
        )
    }
    library.editing?.let { (path, edit) ->
        NovelBackgroundEditor(
            uri = path,
            dim = dim,
            initial = edit,
            onApply = { updated, mask -> library.apply(path, updated, mask) },
            onDismiss = library::dismissEditor,
        )
    }
}
