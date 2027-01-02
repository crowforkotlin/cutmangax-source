package com.crow.base.tools.paging

import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob

/**
 * 单个标签的可替换分页缓存子作用域。
 *
 * 每次 [replace] 都会取消该标签上一次查询的缓存任务，再创建挂在父作用域下的子 [SupervisorJob]；
 * 父作用域取消时子任务随之取消，不同标签各持一个实例，互不影响。
 */
class PagingCacheScope(
    private val parent: CoroutineScope,
) {
    private var mChildJob: CompletableJob? = null

    @Synchronized
    fun replace(): CoroutineScope {
        clear()
        val childJob = SupervisorJob(parent.coroutineContext[Job])
        mChildJob = childJob
        return CoroutineScope(parent.coroutineContext + childJob)
    }

    /** 退出账号后没有下一个查询接替，仍需取消正在加载的旧分页。 */
    @Synchronized
    fun clear() {
        mChildJob?.cancel()
        mChildJob = null
    }
}
