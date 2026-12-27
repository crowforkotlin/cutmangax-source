package com.crow.module_book.ui.helper

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * 小说背景图的本地副本。
 *
 * 为什么要拷贝一份而不是直接存系统返回的 URI：
 * 相册选图（Photo Picker / ACTION_GET_CONTENT）只给一次性的临时读权限，
 * 拿不到可持久化的授权，重进应用后 URI 就失效了，背景图变空白。
 * 只有 SAF 的 OpenDocument 能 `takePersistableUriPermission`，但它在很多机型上
 * 只弹「文件」界面、进不了相册。所以两条路都选完之后**统一把字节拷进应用私有目录**，
 * 存自己的绝对路径——既不受权限生命周期影响，也离线可用。
 */
object NovelBackgroundStore {
    private const val DIR = "novel_bg"
    private const val LEGACY_NAME = "background.img"
    private val UUID_NAME = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

    private fun dir(context: Context): File = File(context.filesDir, DIR)

    /**
     * 把选中的图片复制进来，返回新路径；失败返回 null（调用方保持原值）。
     *
     * 每次导入使用新的 UUID 文件名，先写临时文件并校验图片边界，再改名发布：
     * 中途失败不会覆盖已有背景，也不会让图片加载复用旧路径的缓存。
     */
    fun import(
        context: Context,
        uri: Uri,
    ): String? =
        runCatching {
            val dir = dir(context)
            if (!dir.exists() && !dir.mkdirs()) return null
            val target = File(dir, UUID.randomUUID().toString())
            val part = File(dir, "${target.name}.part")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    part.outputStream().use { output -> input.copyTo(output) }
                } ?: return null
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(part.absolutePath, options)
                if (options.outWidth <= 0 || options.outHeight <= 0) {
                    part.delete()
                    return null
                }
                if (!part.renameTo(target)) {
                    part.delete()
                    return null
                }
                target.absolutePath
            } catch (t: Throwable) {
                part.delete()
                target.delete()
                throw t
            }
        }.getOrNull()

    /** 备份用：只读取本类私有目录下的背景图，路径不合法、文件缺失或超过上限都返回 null。 */
    fun readBytes(
        context: Context,
        path: String?,
        maxBytes: Long,
    ): ByteArray? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val file = File(path)
            if (file.parentFile?.canonicalFile != dir(context).canonicalFile) return null
            if (!file.isFile || file.length() <= 0L || file.length() > maxBytes) return null
            file.readBytes()
        }.getOrNull()
    }

    /**
     * 从备份字节恢复背景图，返回新的私有路径；失败返回 null（调用方保持原背景）。
     *
     * 和相册导入一样先写临时文件并校验图片边界，再以新的 UUID 文件名发布：
     * 备份里的旧路径不可信，也不应让新设备沿用原设备的绝对路径。
     */
    fun importBytes(
        context: Context,
        bytes: ByteArray,
    ): String? =
        runCatching {
            if (bytes.isEmpty()) return null
            val dir = dir(context)
            if (!dir.exists() && !dir.mkdirs()) return null
            val target = File(dir, UUID.randomUUID().toString())
            val part = File(dir, "${target.name}.part")
            try {
                part.outputStream().use { output -> output.write(bytes) }
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(part.absolutePath, options)
                if (options.outWidth <= 0 || options.outHeight <= 0) {
                    part.delete()
                    return null
                }
                if (!part.renameTo(target)) {
                    part.delete()
                    return null
                }
                target.absolutePath
            } catch (t: Throwable) {
                part.delete()
                target.delete()
                throw t
            }
        }.getOrNull()

    /**
     * 清理不再使用的背景图文件。
     *
     * 只允许删除私有 novel_bg 目录下本类生成的 UUID 文件名或旧版 background.img，
     * 持久化设置里的任意路径一律忽略。
     */
    fun clear(
        context: Context,
        path: String?,
    ) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.parentFile?.canonicalFile != dir(context).canonicalFile) return
            val name = file.name
            if (name != LEGACY_NAME && !UUID_NAME.matches(name)) return
            file.delete()
        }
    }
}
