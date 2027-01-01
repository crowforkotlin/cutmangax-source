package com.crow.cutmangax.services

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.GLOBAL_EVENT
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.config.hasValidUpdateUrl
import com.crow.module_main.model.config.shouldPromptUpdate
import com.crow.module_main.network.AppRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

/**
 * 后台轮询远程配置。
 *
 * 只做两件事：公告和版本检查。两者都来自签名过的 JSON，所以这里是
 * "取到就用、取不到就等下一轮"，没有解密、没有密钥协商。
 */
class MainService : LifecycleService() {
    private var mServiceJob: Job? = null
    private var mObserver: MainServiceObserver? = null

    /** 稳定态轮询间隔。 */
    private val mIdleInterval = 1000L * 60L

    /**
     * 有未读公告时的重试间隔。
     *
     * 公告只在"用户正在看"的时候才有意义：投递那一刻界面可能还没订阅或已经退到后台，
     * 事件就丢了。用短间隔反复投递，等界面回到前台时补上，而不是整整等一分钟。
     */
    private val mPendingInterval = 1000L * 10L

    /**
     * 未读公告的重试上限。
     *
     * 用户长时间不打开应用时不能无限短间隔地打服务器；超过上限退回稳定态间隔，
     * 下一次启动会重新走一轮短间隔。
     */
    private val mPendingRetryLimit = 12

    inner class MainServiceObserver : LifecycleEventObserver {
        override fun onStateChanged(
            source: LifecycleOwner,
            event: Lifecycle.Event,
        ) {
            when (event) {
                Lifecycle.Event.ON_START -> onCreate(get<AppRepository>())
                Lifecycle.Event.ON_STOP -> mServiceJob?.cancel()
                else -> Unit
            }
        }

        private fun onCreate(repository: AppRepository) {
            mServiceJob?.cancel()
            // 任何未捕获异常都会结束协程，这里重建一次而不是让服务静默失活
            mServiceJob =
                lifecycleScope.launch(Dispatchers.IO) {
                    var pendingRetries = 0
                    var failures = 0
                    while (isActive) {
                        val noticePending =
                            try {
                                poll(repository).also { failures = 0 }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                failures = (failures + 1).coerceAtMost(4)
                                delay(mIdleInterval * (1 shl failures))
                                continue
                            }
                        if (noticePending && pendingRetries < mPendingRetryLimit) {
                            pendingRetries++
                            delay(mPendingInterval)
                        } else {
                            if (!noticePending) pendingRetries = 0
                            delay(mIdleInterval)
                        }
                    }
                }
        }

        /**
         * 拉一次配置。
         *
         * @return 是否有未读公告还没被界面消费，调用方据此决定下一轮等多久。
         */
        private suspend fun poll(repository: AppRepository): Boolean {
            var noticePending = false
            var failure: Throwable? = null
            repository.notice().onFailure { failure = it }.onSuccess { notice ->
                if (notice.isUnread()) {
                    noticePending = true
                    // 粘性通道（replay = 1）：界面此刻没订阅也没关系，订阅时会补收最近一条。
                    FlowBus
                        .withStick<Any>(FlowBus.ANNOUNCEMENT)
                        .postViewScope(BaseValue(MangaXStrings.NoticeDialog, notice))
                }
            }
            // 关掉"自动检查更新"就不轮询版本：公告仍照常拉，只是不再主动弹更新窗。
            // 设置页里的「检查更新」走另一条路径，不受这个开关影响。
            if (MangaXPreferencesConfig.mAutoCheckUpdate) {
                repository.update().onFailure { failure = it }.onSuccess { update ->
                    // 后台轮询只过滤同版本：显式忽略会持久化，暂缓只保留到进程退出。
                    // 用户主动检查更新走另一条路径，不受忽略与暂缓状态影响。
                    // 没有合法下载节点时静默跳过，避免重复弹出无法继续的提示。
                    val shouldPrompt =
                        shouldPromptUpdate(
                            currentVersionCode = getCurrentVersionCode(),
                            latestVersionCode = update.latest.versionCode,
                            force = update.force,
                            skippedVersionCode = MangaXPreferencesConfig.mSkipUpdateVersion,
                            forceVersionCode = update.forceVersionCode,
                        )
                    if (!shouldPrompt || !hasValidUpdateUrl(update.latest.urls)) return@onSuccess
                    FlowBus
                        .withUnSafety<Any>(GLOBAL_EVENT)
                        .postViewScope(BaseValue(MangaXStrings.UpdateDialog, update))
                }
            }
            failure?.let { throw it }
            return noticePending
        }

        /** 本地已读版本小于远端版本即可弹；与 NoticeDialog 的判定保持一致。 */
        private fun Notice.isUnread(): Boolean = version > MangaXPreferencesConfig.mNoticeVersion
    }

    override fun onCreate() {
        super.onCreate()
        if (mObserver == null) {
            val observer = MainServiceObserver()
            mObserver = observer
            androidx.lifecycle.ProcessLifecycleOwner
                .get()
                .lifecycle
                .addObserver(observer)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mServiceJob?.cancel()
        mObserver?.let {
            androidx.lifecycle.ProcessLifecycleOwner
                .get()
                .lifecycle
                .removeObserver(it)
        }
    }
}
