package com.crow.module_discover.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal enum class TagStatus { Idle, Loading, Ready, Failed }

internal data class TagState<T>(
    val value: T? = null,
    val status: TagStatus = TagStatus.Idle,
)

/** 失败后仅由用户重试，取消后允许再次进入时加载。 */
internal class TagLoader<T>(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> T?,
) {
    var state by mutableStateOf(TagState<T>())
        private set

    fun load(retry: Boolean = false) {
        if (state.status != TagStatus.Idle && !(retry && state.status == TagStatus.Failed)) return
        state = state.copy(status = TagStatus.Loading)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                currentCoroutineContext().ensureActive()
                val value = fetch() ?: error("标签为空")
                state = TagState(value, TagStatus.Ready)
            } catch (cancelled: CancellationException) {
                state = state.copy(status = TagStatus.Idle)
                throw cancelled
            } catch (_: Exception) {
                state = state.copy(status = TagStatus.Failed)
            }
        }
    }
}
