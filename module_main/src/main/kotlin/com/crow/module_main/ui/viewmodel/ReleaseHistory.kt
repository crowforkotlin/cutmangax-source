package com.crow.module_main.ui.viewmodel

import com.crow.module_main.model.config.Changelog
import com.crow.module_main.model.config.Release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class HistoryLoad { IDLE, LOADING, READY, FAILED }

internal data class ReleaseHistoryState(
    val load: HistoryLoad = HistoryLoad.IDLE,
    val releases: List<Release> = emptyList(),
) {
    val loading: Boolean get() = load == HistoryLoad.LOADING || load == HistoryLoad.IDLE
    val failed: Boolean get() = load == HistoryLoad.FAILED
}

/** 只在设置页的生命周期内保留版本记录，刷新失败时仍可查看上次成功的内容。 */
internal class ReleaseHistory(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> Result<Changelog>,
) {
    private val current = MutableStateFlow(ReleaseHistoryState())
    val state = current.asStateFlow()

    fun load(refresh: Boolean = false) {
        val before = current.value
        if (before.load == HistoryLoad.LOADING || (!refresh && before.load != HistoryLoad.IDLE)) return
        val pending = before.copy(load = HistoryLoad.LOADING)
        if (!current.compareAndSet(before, pending)) return
        scope.launch {
            current.value =
                try {
                    val releases = fetch().getOrThrow().releases
                    ReleaseHistoryState(HistoryLoad.READY, releases)
                } catch (cancelled: CancellationException) {
                    current.value = before
                    throw cancelled
                } catch (_: Exception) {
                    before.copy(load = HistoryLoad.FAILED)
                }
        }
    }
}
