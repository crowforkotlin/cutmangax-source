package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.R
import java.util.concurrent.atomic.AtomicLong

@Composable
internal fun rememberShelfAccountRevision(): String {
    var revision by remember { mutableStateOf(MangaXPreferencesConfig.copyNameRevision()) }
    DisposableEffect(Unit) {
        val listener: () -> Unit = { revision = MangaXPreferencesConfig.copyNameRevision() }
        MangaXPreferencesConfig.addCopyNameListener(listener)
        revision = MangaXPreferencesConfig.copyNameRevision()
        onDispose { MangaXPreferencesConfig.removeCopyNameListener(listener) }
    }
    return revision
}

internal class ShelfUndoController(
    private val account: String,
) {
    var policy by mutableStateOf(ShelfUndoPolicy())
        private set
    private var lastRequest by mutableStateOf<ShelfMutation?>(null)
    var needsSync by mutableStateOf(account.isNotBlank())
        private set
    private var syncing = false
    private val initialRevision = sequence.incrementAndGet()

    val historyRevision: Long
        get() = if (policy.pending != null) -1 else lastRequest?.id ?: initialRevision

    fun begin(
        key: ShelfKey,
        collect: Boolean,
    ): ShelfMutation? {
        if (needsSync) return null
        val request = ShelfMutation(sequence.incrementAndGet(), key, collect)
        val next = policy.begin(request)
        if (next.pending != request) return null
        policy = next
        lastRequest = request
        return request
    }

    fun finish(
        id: Long,
        current: ShelfKey?,
        success: Boolean,
        uncertain: Boolean,
    ): Boolean {
        val request = policy.pending?.takeIf { it.id == id } ?: return false
        policy = policy.finish(id, current, success)
        if (request.key != current) return false
        needsSync = uncertain
        return true
    }

    fun acceptsHistory(
        revision: Long,
        current: ShelfKey?,
    ): Boolean =
        current?.account == account && revision >= 0 && revision == historyRevision && (lastRequest == null || lastRequest?.key == current)

    fun beginSync(): Boolean {
        if (!needsSync || syncing) return false
        syncing = true
        return true
    }

    fun endSync(
        revision: Long,
        current: ShelfKey?,
        success: Boolean,
    ) {
        if (revision != historyRevision) return
        syncing = false
        if (success && acceptsHistory(revision, current)) needsSync = false
    }

    fun dismiss(snapshot: ShelfMutation) {
        if (policy.offer == snapshot) policy = policy.copy(offer = null)
    }

    fun undo(
        snapshot: ShelfMutation,
        current: ShelfKey?,
        collected: Boolean,
    ): ShelfMutation? {
        if (!policy.canUndo(snapshot, current, collected)) return null
        return begin(snapshot.key, true)
    }

    private companion object {
        val sequence = AtomicLong()
    }
}

@Composable
internal fun ShelfUndoContent(
    controller: ShelfUndoController,
    currentKey: () -> ShelfKey?,
    collected: Boolean,
    onUndo: (ShelfMutation) -> Unit,
    content: @Composable () -> Unit,
) {
    val host = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestKey by rememberUpdatedState(currentKey)
    val latestCollected by rememberUpdatedState(collected)
    val latestUndo by rememberUpdatedState(onUndo)
    val message = stringResource(R.string.book_remove_success)
    val action = stringResource(R.string.book_shelf_undo)
    val multiline = LocalConfiguration.current.screenWidthDp < 360 || LocalDensity.current.fontScale >= 1.3f
    val snapshot = controller.policy.offer
    val key = currentKey()

    DisposableEffect(lifecycle, controller) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) controller.policy.offer?.let(controller::dismiss)
            }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(snapshot, key, collected, lifecycle) {
        if (snapshot == null) return@LaunchedEffect
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !controller.policy.canUndo(snapshot, key, collected)) {
            controller.dismiss(snapshot)
            return@LaunchedEffect
        }
        val result = host.showSnackbar(message, action, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) {
            controller.undo(snapshot, latestKey(), latestCollected)?.let(latestUndo)
        }
        controller.dismiss(snapshot)
    }
    Box(Modifier.fillMaxSize()) {
        content()
        SnackbarHost(
            hostState = host,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(12.dp),
        ) { data ->
            Snackbar(snackbarData = data, actionOnNewLine = multiline)
        }
    }
}
