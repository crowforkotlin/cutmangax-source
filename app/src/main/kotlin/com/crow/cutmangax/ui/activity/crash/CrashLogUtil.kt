package com.crow.cutmangax.ui.activity.crash

import android.content.Context
import android.os.Build
import com.crow.base.tools.coroutine.withNonCancellableContext
import com.crow.base.tools.coroutine.withUIContext
import com.crow.base.tools.extensions.createFileInCacheDir
import com.crow.base.tools.extensions.error
import com.crow.base.tools.extensions.getUriCompat
import com.crow.base.tools.extensions.toShareIntent
import com.crow.base.tools.extensions.toast
import com.crow.cutmangax.BuildConfig

/**
 * 导出崩溃日志。
 *
 * 之前有三处偏差，导致分享出去的日志无法定位问题：
 * 1. 版本号取自 `com.crow.base.BuildConfig`（lib_base 模块的值），不是 app 的；
 * 2. 只导 `logcat *:E -d`，抓的是整个 buffer，里面常混着更早的、已修复的旧崩溃，
 *    真正这次崩溃的 `D`/`W` 级线索反而被过滤掉；
 * 3. 本次崩溃堆栈没有写进文件——界面拿得到 exception，却没有传下来。
 *
 * 现在改为：先写本次崩溃堆栈（带时间与版本），再附上以崩溃前一段时间为界的 logcat。
 */
class CrashLogUtil(
    private val context: Context,
) {
    /**
     * @param throwable 本次崩溃的异常；为 null 时只导出 logcat 与环境信息。
     */
    suspend fun dumpLogs(throwable: Throwable? = null) =
        withNonCancellableContext {
            runCatching {
                val file = context.createFileInCacheDir(LOG_FILE_NAME)
                file.appendText(buildHeader(throwable))
                file.appendText(dumpLogcat())

                context.startActivity(file.getUriCompat(context).toShareIntent(context, "text/plain"))
            }.onFailure {
                it.stackTraceToString().error()
                withUIContext { toast("Failed to get logs") }
            }
        }

    private fun buildHeader(throwable: Throwable?): String =
        buildString {
            appendLine("========== crash report ==========")
            appendLine("Crash time: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())}")
            appendLine("Thread: ${Thread.currentThread().name}")
            appendLine()
            appendLine(getDebugInfo())
            appendLine()
            if (throwable != null) {
                appendLine("========== stack trace ==========")
                appendLine(throwable.stackTraceToString())
                // 被 cause 包裹时把每一层都展开，避免只看到外层的一行信息。
                var cause = throwable.cause
                while (cause != null && cause !== throwable) {
                    appendLine("========== caused by ==========")
                    appendLine(cause.stackTraceToString())
                    cause = cause.cause
                }
            } else {
                appendLine("========== stack trace ==========")
                appendLine("(not provided by caller)")
            }
            appendLine()
            appendLine("========== logcat ==========")
        }

    /**
     * 导出 logcat。
     *
     * 崩溃后系统会连写大量 E 级日志，只取 `*:E` 会丢掉崩溃前的上下文；
     * 这里取全部优先级，并把行数限制在崩溃附近，避免文件过大无法分享。
     */
    private fun dumpLogcat(): String =
        runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "time", "-t", LOGCAT_TAIL_LINES))
            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            text
        }.getOrElse { "logcat unavailable: ${it.javaClass.simpleName}: ${it.message}" }

    fun getDebugInfo(): String =
        """
        App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
        Android version: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
        Android build ID: ${Build.DISPLAY}
        Device brand: ${Build.BRAND}
        Device manufacturer: ${Build.MANUFACTURER}
        Device name: ${Build.DEVICE}
        Device model: ${Build.MODEL}
        Device product name: ${Build.PRODUCT}
        """.trimIndent()

    private companion object {
        const val LOG_FILE_NAME = "PasteMangaX_Crash_Logs.txt"

        /** 崩溃前后足够覆盖一次复现的日志行数。 */
        const val LOGCAT_TAIL_LINES = "3000"
    }
}
