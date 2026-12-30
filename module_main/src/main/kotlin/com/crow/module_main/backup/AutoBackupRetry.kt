package com.crow.module_main.backup

import android.content.Context
import android.content.SharedPreferences
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.runBlocking
import java.util.UUID
import java.util.concurrent.Executors

internal object AutoBackupRetry {
    enum class EnqueueResult { SCHEDULED, SUPERSEDED, FAILED }

    private const val PREFS = "auto_backup_retry"
    private const val TOKEN = "token"
    private const val NAME = "name"
    private const val BINDING = "binding"
    private const val DIGEST = "digest"
    private const val ATTEMPTS = "attempts"
    private val uploadLock = Any()
    private val cleanupWorker = Executors.newSingleThreadExecutor()
    private var appContext: Context? = null
    private var active: AutoBackupCancellation? = null

    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun interrupt() {
        active?.cancel()
        val context = appContext ?: return
        val token = prefs(context).getString(TOKEN, null) ?: return
        cleanupWorker.execute {
            synchronized(this) {
                if (isCurrent(context, token)) cancel(context)
            }
        }
    }

    @Synchronized
    fun cancel(context: Context) {
        active?.cancel()
        prefs(context)
            .edit()
            .remove(TOKEN)
            .remove(NAME)
            .remove(BINDING)
            .remove(DIGEST)
            .remove(ATTEMPTS)
            .commit()
        AutoBackupScheduler.cancelRetry(context)
    }

    @Synchronized
    fun enqueue(
        context: Context,
        name: String,
        binding: String,
        digest: String,
    ): EnqueueResult {
        appContext = context.applicationContext
        val p = prefs(context)
        if (!AutoBackupPolicy.isOwnBackupFileName(name)) {
            return EnqueueResult.SUPERSEDED
        }
        active?.cancel()
        val token = UUID.randomUUID().toString()
        val saved =
            p
                .edit()
                .putString(TOKEN, token)
                .putString(NAME, name)
                .putString(BINDING, binding)
                .putString(DIGEST, digest)
                .putInt(ATTEMPTS, 0)
                .commit()
        if (saved && AutoBackupScheduler.scheduleRetry(context, token)) return EnqueueResult.SCHEDULED
        cancel(context)
        return EnqueueResult.FAILED
    }

    @Synchronized
    fun isCurrent(
        context: Context,
        token: String?,
    ): Boolean = AutoBackupRetryPolicy.isCurrent(token, prefs(context).getString(TOKEN, null))

    @Synchronized
    fun hasPending(context: Context): Boolean = prefs(context).contains(TOKEN)

    fun reconcile(context: Context) {
        synchronized(this) { appContext = context.applicationContext }
        val pending =
            synchronized(this) {
                val p = prefs(context)
                val token = p.getString(TOKEN, null) ?: return
                val binding = p.getString(BINDING, null) ?: return
                token to binding
            }
        val (token, binding) = pending
        if (AutoBackupCloud.authorizedConfig(context, binding) == null) {
            synchronized(this) {
                if (isCurrent(context, token)) cancel(context)
            }
            return
        }
        val failed =
            synchronized(this) {
                if (!isCurrent(context, token)) return
                when (AutoBackupScheduler.hasRetry(context, token)) {
                    true, null -> false
                    false -> !AutoBackupScheduler.scheduleRetry(context, token)
                }
            }
        if (failed) fail(context, token)
    }

    @Synchronized
    fun finish(
        context: Context,
        token: String,
    ): Boolean {
        if (!isCurrent(context, token)) return false
        prefs(context)
            .edit()
            .remove(TOKEN)
            .remove(NAME)
            .remove(BINDING)
            .remove(DIGEST)
            .remove(ATTEMPTS)
            .commit()
        return true
    }

    fun fail(
        context: Context,
        token: String,
    ) {
        val binding =
            synchronized(this) {
                if (!isCurrent(context, token)) null else prefs(context).getString(BINDING, null)
            }
        if (binding != null) AutoBackupCloud.complete(context, token, binding, AutoBackupCloudStatus.FAILED)
    }

    // 上传串行化，旧请求即使正在退出，也必须先于新请求结束。
    fun run(
        context: Context,
        token: String,
        cancellation: AutoBackupCancellation,
    ): Boolean =
        synchronized(uploadLock) upload@{
            val request =
                synchronized(this) request@{
                    if (!isCurrent(context, token) || cancellation.isCancelled()) return@request null
                    val p = prefs(context)
                    val name = p.getString(NAME, null)
                    val binding = p.getString(BINDING, null)
                    val attempts = p.getInt(ATTEMPTS, 0)
                    if (name == null || binding == null) {
                        return@request null
                    }
                    val digest = p.getString(DIGEST, null) ?: return@request null
                    active = cancellation
                    Request(name, binding, attempts, digest)
                } ?: run {
                    if (!cancellation.isCancelled()) fail(context, token)
                    return@upload false
                }
            val accountChanged: () -> Unit = {
                cancellation.cancel()
                cleanupWorker.execute {
                    synchronized(this) {
                        if (isCurrent(context, token)) cancel(context)
                    }
                }
            }
            MangaXPreferencesConfig.addCopyNameListener(accountChanged)
            try {
                val (name, binding, attempts, digest) = request
                val config = AutoBackupCloud.authorizedConfig(context, binding)
                val content = if (config != null) AutoBackupRepository.readManagedBackup(context, name, digest) else null
                if (config == null || content == null || attempts >= AutoBackupRetryPolicy.MAX_ATTEMPTS) {
                    AutoBackupCloud.complete(context, token, binding, AutoBackupCloudStatus.FAILED)
                    return@upload false
                }
                val started =
                    synchronized(this) {
                        isCurrent(context, token) && !cancellation.isCancelled() &&
                            prefs(context).edit().putInt(ATTEMPTS, attempts + 1).commit()
                    }
                if (!started) {
                    if (!cancellation.isCancelled()) fail(context, token)
                    return@upload false
                }
                val result =
                    runCatching { runBlocking { WebDavClient.upload(config, content, cancellation) } }
                        .getOrElse { Result.failure(it) }
                val outcome =
                    AutoBackupRetryPolicy.result(
                        isCurrent(context, token),
                        cancellation.isCancelled(),
                        attempts + 1,
                        result.exceptionOrNull(),
                    )
                when (outcome) {
                    AutoBackupRetryPolicy.Result.SUCCESS -> {
                        AutoBackupCloud.complete(context, token, binding, AutoBackupCloudStatus.SUCCESS)
                        false
                    }
                    AutoBackupRetryPolicy.Result.RETRY -> true
                    AutoBackupRetryPolicy.Result.FAILED -> {
                        AutoBackupCloud.complete(context, token, binding, AutoBackupCloudStatus.FAILED)
                        false
                    }
                    AutoBackupRetryPolicy.Result.OBSOLETE -> false
                }
            } finally {
                MangaXPreferencesConfig.removeCopyNameListener(accountChanged)
                synchronized(this) {
                    if (active === cancellation) active = null
                }
            }
        }

    private data class Request(
        val name: String,
        val binding: String,
        val attempts: Int,
        val digest: String,
    )
}
