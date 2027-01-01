package com.crow.module_home.ui.viewmodel

import kotlinx.coroutines.Job

/** 空列表启动加载，非空列表只在接近末项时预取。 */
internal fun recommendationLoadSignal(
    total: Int,
    lastVisible: Int,
    canLoad: Boolean,
    distance: Int = 6,
): Int =
    if (canLoad && (total == 0 || lastVisible >= 0 && lastVisible >= total - distance)) {
        total
    } else {
        -1
    }

/** 仅当前请求可以写入分页状态和结束加载。 */
internal class RecommendationOwnership {
    private var generation = 0L
    private var job: Job? = null

    fun begin(): Long = ++generation

    fun owns(token: Long): Boolean = token == generation

    fun invalidate() {
        generation++
        job?.cancel()
        job = null
    }

    fun attach(
        token: Long,
        request: Job,
    ) {
        if (owns(token)) job = request else request.cancel()
    }

    fun finish(
        token: Long,
        release: () -> Unit,
    ): Boolean {
        if (!owns(token)) return false
        job = null
        release()
        return true
    }

    fun ifOwned(
        token: Long,
        action: () -> Unit,
    ) {
        if (owns(token)) action()
    }
}
