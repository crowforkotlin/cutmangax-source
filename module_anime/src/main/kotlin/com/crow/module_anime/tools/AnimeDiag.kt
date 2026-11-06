package com.crow.module_anime.tools

import com.crow.base.application.app
import java.io.File

/**
 * 番剧初始化的诊断日志。
 *
 * 写到 App 外部私有目录（/sdcard/Android/data/<pkg>/files/diag/），
 * 不需要存储权限，且能被 `adb pull` 取到。Flyme 会过滤 release 应用的
 * logcat，抓不到网络层错误，只能落到文件里。
 *
 * 只在初始化链路里调用，正常运行时几乎没有开销。
 */
object AnimeDiag {

    private const val FILE_NAME = "anime_init.log"

    /** 超过这个大小就整体清空重来，避免长期累积。 */
    private const val MAX_BYTES = 64L * 1024

    private val logFile: File by lazy {
        File(app.getExternalFilesDir("diag"), FILE_NAME)
    }

    fun log(message: String) {
        runCatching {
            logFile.parentFile?.mkdirs()
            if (logFile.length() > MAX_BYTES) logFile.delete()
            logFile.appendText("${System.currentTimeMillis()} $message\n")
        }
    }

    /** 清空上一次的记录，避免多次启动混在一起。 */
    fun reset() {
        runCatching { logFile.delete() }
    }

    fun path(): String = logFile.absolutePath
}
