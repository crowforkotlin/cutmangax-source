package com.crow.cutmangax.services

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.module_main.model.config.Notice
import com.crow.module_main.network.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

/** 公告重试间隔与版本检查相互独立。 */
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
            val notice = repository.notice().getOrThrow()
            if (!notice.isUnread()) return false
            FlowBus
                .withStick<Any>(FlowBus.ANNOUNCEMENT)
                .postViewScope(BaseValue(MangaXStrings.NoticeDialog, notice))
            return true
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
