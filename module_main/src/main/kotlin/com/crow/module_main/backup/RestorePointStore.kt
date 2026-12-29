package com.crow.module_main.backup

import android.content.Context
import kotlinx.coroutines.CancellationException
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter

/**
 * 恢复前安全副本保存失败时抛出的专用异常。
 *
 * 携带可映射到本地化提示的原因分类，不把底层异常文本直接展示给界面；
 * 调用方必须在继续写入任何用户数据前中止恢复。
 */
class RestorePointException(
    val reason: RestorePointException.Reason = RestorePointException.Reason.IO,
    message: String? = null,
    cause: Throwable? = null,
) : IOException(message ?: reason.name, cause) {
    enum class Reason {
        IO,
        TOO_LARGE,
        INVALID,
        OMITTED_ASSETS,
    }
}

/**
 * 恢复前安全副本存储。
 *
 * 只在 noBackupFilesDir 下的专用目录保留固定一份 JSON，不参与定期备份轮转，也不扫描目录；
 * 写入先落到同目录临时文件并刷盘，再原子替换目标文件，任何一步失败都保留旧副本。
 * 读取按需流式解析，不在内存中长期持有快照对象。
 * 默认用同目录 File.renameTo 覆盖：Android/Linux 的 rename 会原子替换旧副本；
 * 桌面 JVM 的 renameTo 不能覆盖已有文件，测试可注入原子移动实现，禁止先删目标或非原子复制。
 */
class RestorePointStore(
    private val directory: File,
    private val maxBytes: Long = MAX_BYTES,
    private val moveFile: (File, File) -> Boolean = { temp, target -> temp.renameTo(target) },
) {
    constructor(context: Context) : this(directoryOf(context), MAX_BYTES)

    val file: File
        get() = File(directory, FILE_NAME)

    fun exists(): Boolean = file.isFile

    fun lastModifiedMillis(): Long? = file.takeIf { it.isFile }?.lastModified()?.takeIf { it > 0L }

    fun save(snapshot: BackupSnapshot) =
        synchronized(lock) {
            val text =
                try {
                    BackupCodec.encode(snapshot, maxBytes)
                } catch (error: BackupTooLargeException) {
                    throw RestorePointException(
                        RestorePointException.Reason.TOO_LARGE,
                        "restore point exceeds maximum size",
                        error,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    throw RestorePointException(
                        RestorePointException.Reason.IO,
                        "failed to encode restore point",
                        error,
                    )
                }
            val target = file
            val temp = File(directory, TEMP_FILE_NAME)
            try {
                if (directory.exists() && !directory.isDirectory) {
                    throw RestorePointException(
                        RestorePointException.Reason.IO,
                        "restore point directory is not a directory",
                    )
                }
                if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) {
                    throw RestorePointException(
                        RestorePointException.Reason.IO,
                        "restore point directory unavailable",
                    )
                }
                if (target.exists() && !target.isFile) {
                    throw RestorePointException(
                        RestorePointException.Reason.IO,
                        "restore point target is not a file",
                    )
                }
                // 用 UTF-8 缓冲写入临时文件并同步文件描述符，避免整份文本再复制一份字节数组。
                FileOutputStream(temp).use { output ->
                    BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8)).use { writer ->
                        writer.write(text)
                        writer.flush()
                        output.fd.sync()
                    }
                }
                if (!moveFile(temp, target)) {
                    throw RestorePointException(
                        RestorePointException.Reason.IO,
                        "restore point replace failed",
                    )
                }
            } catch (error: RestorePointException) {
                temp.delete()
                throw error
            } catch (error: CancellationException) {
                temp.delete()
                throw error
            } catch (error: Exception) {
                temp.delete()
                throw RestorePointException(
                    RestorePointException.Reason.IO,
                    "failed to save restore point",
                    error,
                )
            }
        }

    fun read(limit: Long = maxBytes): BackupSnapshot? =
        synchronized(lock) {
            val target = file
            if (!target.exists()) return null
            if (!target.isFile) {
                throw RestorePointException(
                    RestorePointException.Reason.INVALID,
                    "restore point is not a file",
                )
            }
            val text =
                try {
                    FileInputStream(target).use { input ->
                        BackupCodec.readText(input, target.length(), limit)
                    }
                } catch (error: BackupTooLargeException) {
                    throw RestorePointException(
                        RestorePointException.Reason.TOO_LARGE,
                        "restore point exceeds maximum size",
                        error,
                    )
                } catch (error: IllegalArgumentException) {
                    throw RestorePointException(
                        RestorePointException.Reason.INVALID,
                        "invalid restore point text",
                        error,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    throw RestorePointException(
                        RestorePointException.Reason.IO,
                        "failed to read restore point",
                        error,
                    )
                }
            return BackupCodec.decode(text, limit).getOrElse { error ->
                if (error is CancellationException) throw error
                val reason =
                    if (error is BackupTooLargeException) {
                        RestorePointException.Reason.TOO_LARGE
                    } else {
                        RestorePointException.Reason.INVALID
                    }
                throw RestorePointException(reason, "invalid restore point", error)
            }
        }

    companion object {
        const val DIRECTORY_NAME = "restore_point"
        const val FILE_NAME = "restore-point.json"
        const val TEMP_FILE_NAME = "$FILE_NAME.tmp"
        const val MAX_BYTES: Long = BackupCodec.MAX_BYTES

        private val lock = Any()

        fun directoryOf(context: Context): File = File(context.noBackupFilesDir, DIRECTORY_NAME)
    }
}
