package com.crow.base.ui.compose

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.crow.base.tools.extensions.ToastDedupPolicy
import com.crow.base.tools.extensions.toast
import kotlinx.coroutines.delay
import java.lang.ref.WeakReference

internal class FeedbackSession {
    private val dedup = ToastDedupPolicy()
    private var sequence = 0L
    var current: FeedbackMessage? = null
        private set

    fun show(
        message: String,
        now: Long,
    ): FeedbackMessage? {
        if (!dedup.shouldShow(message, now)) return null
        return FeedbackMessage(message, ++sequence).also { current = it }
    }

    fun expire(id: Long): Boolean {
        if (current?.id != id) return false
        current = null
        return true
    }

    fun clear() {
        current = null
        dedup.reset()
    }
}

internal data class FeedbackMessage(
    val text: String,
    val id: Long,
)

private class FeedbackWindow(
    activity: Activity,
) {
    val activity = WeakReference(activity)
    val session = FeedbackSession()
    var message by mutableStateOf<FeedbackMessage?>(null)
}

private val mainHandler = Handler(Looper.getMainLooper())

// 窗口由组合持有，排队消息不能延长 Activity 的生命周期。
@Volatile
private var activeWindow: WeakReference<FeedbackWindow>? = null

/** 仅用于已完成的短提示。没有可用窗口时保留系统提示。 */
fun successFeedback(message: String) {
    if (message.isBlank()) return
    val target = activeWindow?.get()
    val deliver =
        Runnable {
            val current = activeWindow?.get()
            if (current !== target) return@Runnable
            val activity = current?.activity?.get()
            if (current == null || activity == null || activity.isFinishing || activity.isDestroyed ||
                !activity.hasWindowFocus() || !activity.lifecycleIsResumed()
            ) {
                toast(message)
            } else {
                current.session.show(message, SystemClock.elapsedRealtime())?.let { current.message = it }
            }
        }
    if (Looper.myLooper() == Looper.getMainLooper()) deliver.run() else mainHandler.post(deliver)
}

private fun Activity.lifecycleIsResumed(): Boolean =
    (this as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.currentState == Lifecycle.State.RESUMED

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        val base = current.baseContext
        if (base === current) return null
        current = base
    }
    return current as? Activity
}

/** 随窗口组合销毁，保留同一窗口导航后的操作反馈。 */
@Composable
fun SuccessFeedbackHost() {
    val activity = LocalContext.current.findActivity() ?: return
    val lifecycle = (activity as? LifecycleOwner)?.lifecycle ?: return
    val window = remember(activity) { FeedbackWindow(activity) }
    DisposableEffect(window, lifecycle) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> activeWindow = WeakReference(window)
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_DESTROY -> {
                        if (activeWindow?.get() === window) activeWindow = null
                        window.session.clear()
                        window.message = null
                    }
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (activeWindow?.get() === window) activeWindow = null
            window.session.clear()
            window.message = null
        }
    }
    val message = window.message
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(message?.id) {
        if (message != null) {
            val duration =
                accessibility?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = 2500,
                    containsText = true,
                ) ?: 2500
            delay(duration)
            if (window.session.expire(message.id)) window.message = null
        }
    }
    if (message != null) {
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(10f)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 16.dp, end = 16.dp, bottom = 72.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Snackbar(
                modifier = Modifier.widthIn(max = 480.dp),
                shape = MaterialTheme.shapes.small,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            ) {
                Text(
                    text = message.text,
                    modifier =
                        Modifier
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .padding(vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
