package com.crow.cutmangax.services

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.GlobalEvent
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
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
 * 只做两件事：公告和版本检查。两者都来自签名过的 JSON，所以这里是"
 * 取到就用、取不到就等下一轮"，没有解密、没有密钥协商，也没有失败重试的退避逻辑——
 * 一分钟一次本身就已经是退避。
 */
class MainService : LifecycleService() {

    private var mServiceJob: Job? = null
    private var mObserver: MainServiceObserver? = null

    /** 轮询间隔；公告与版本检查共用一条时间线。 */
    private val mInterval = 1000L * 60L

    inner class MainServiceObserver : LifecycleEventObserver {

        override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
            if (event == Lifecycle.Event.ON_CREATE) onCreate(get<AppRepository>())
        }

        private fun onCreate(repository: AppRepository) {
            mServiceJob?.cancel()
            // 任何未捕获异常都会结束协程，这里重建一次而不是让服务静默失活
            mServiceJob = lifecycleScope.launch(Dispatchers.IO + CoroutineExceptionHandler { _, _ -> onCreate(repository) }) {
                while (isActive) {
                    runCatching { poll(repository) }
                    delay(mInterval)
                }
            }
        }

        private suspend fun poll(repository: AppRepository) {
            repository.notice().onSuccess { notice ->
                // 已读版本由公告弹窗自己写回；这里先判一次，避免每分钟都触发一遍弹窗流程
                if (notice.version > MangaXPreferencesConfig.mNoticeVersion) {
                    FlowBus.withUnSafety<Any>(GlobalEvent).postViewScope(BaseValue(MangaXStrings.NoticeDialog, notice))
                }
            }
            repository.update().onSuccess { update ->
                // 后台每分钟轮询一次：用户点过"暂不更新"就跳过该版本，
                // 否则同一个版本会每分钟弹一次，直到用户被逼着更新。
                // 用户主动在设置页点"检查更新"走的是另一条路径，不受这里的过滤影响。
                val shouldPrompt = shouldPromptUpdate(
                    currentVersionCode = getCurrentVersionCode(),
                    latestVersionCode = update.latest.versionCode,
                    force = update.force,
                    skippedVersionCode = MangaXPreferencesConfig.mSkipUpdateVersion
                )
                if (!shouldPrompt) return@onSuccess
                FlowBus.withUnSafety<Any>(GlobalEvent).postViewScope(BaseValue(MangaXStrings.UpdateDialog, update))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (mObserver == null) {
            val observer = MainServiceObserver()
            mObserver = observer
            lifecycle.addObserver(observer)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mServiceJob?.cancel()
        mObserver?.let { lifecycle.removeObserver(it) }
    }
}
