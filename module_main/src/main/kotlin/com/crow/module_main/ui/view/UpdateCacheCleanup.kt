package com.crow.module_main.ui.view

import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.util.Properties

internal const val UPDATE_CACHE_DIRECTORY = "apks"
internal const val UPDATE_APK_NAME = "cutmangax.apk"
internal const val UPDATE_METADATA_NAME = "update.properties"
internal const val UPDATE_ID_KEY = "id"
internal const val UPDATE_SIZE_KEY = "size"
internal const val UPDATE_METADATA_MAX_BYTES = 4L * 1024

internal object UpdateCacheCleanup {
    private val idPattern = Regex("^([1-9][0-9]*)-[0-9a-f]{64}$")

    fun hasTargets(directory: File): Boolean {
        // 启动路径的无锁预检只用于提前跳过；锁内的路径与符号链接校验仍完整保留。
        if (!directory.isDirectory || directory.name != UPDATE_CACHE_DIRECTORY) return false
        val apk = File(directory, UPDATE_APK_NAME)
        if (!apk.isFile || apk.length() <= 0L) return false
        return File(directory, UPDATE_METADATA_NAME).isFile
    }

    fun cleanup(
        directory: File,
        installedVersion: Long,
        verify: (File, Long) -> Boolean,
        writer: Mutex,
    ) {
        // 与下载写入方共用同一把锁；写入中直接跳过，避免删除正在写入或待安装的缓存。
        if (!writer.tryLock()) return
        try {
            cleanupLocked(directory, installedVersion, verify)
        } catch (_: Exception) {
            // 任意异常都保持静默，缓存文件留到下次启动再尝试清理。
        } finally {
            writer.unlock()
        }
    }

    private fun cleanupLocked(
        directory: File,
        installedVersion: Long,
        verify: (File, Long) -> Boolean,
    ) {
        // 只处理 cacheDir/apks 这一层直系目录，目录缺失时快速返回。
        if (!directory.isDirectory || directory.name != UPDATE_CACHE_DIRECTORY) return
        val parent = directory.parentFile ?: return
        val canonicalParent = parent.canonicalFile
        val canonicalDirectory = directory.canonicalFile
        if (canonicalDirectory != File(canonicalParent, UPDATE_CACHE_DIRECTORY)) return

        val apk = directChild(directory, canonicalDirectory, UPDATE_APK_NAME) ?: return
        if (!apk.isFile || apk.length() <= 0L) return
        val metadata = directChild(directory, canonicalDirectory, UPDATE_METADATA_NAME) ?: return
        if (!metadata.isFile) return
        // update.properties 只有 id 与 size 两个字段，超过 4KiB 的异常元数据在加载前拒绝，避免启动 OOM。
        if (metadata.length() > UPDATE_METADATA_MAX_BYTES) return

        val values = Properties().apply { metadata.inputStream().use { load(it) } }
        val id = values.getProperty(UPDATE_ID_KEY) ?: return
        val size = values.getProperty(UPDATE_SIZE_KEY)?.toLongOrNull() ?: return
        if (size <= 0L || size != apk.length()) return

        val version =
            idPattern
                .matchEntire(id)
                ?.groupValues
                ?.get(1)
                ?.toLongOrNull() ?: return
        // 只有目标版本已安装（含同版和旧版）才做包解析；待安装的新版本保持原样。
        if (version <= 0L || version > installedVersion) return
        if (!verify(apk, version)) return

        // 全部校验通过才删包，成功后再删元数据；不遍历目录，不触碰分片和其他文件。
        if (!apk.delete()) return
        runCatching { metadata.delete() }
    }

    private fun directChild(
        directory: File,
        canonicalDirectory: File,
        name: String,
    ): File? {
        val file = File(directory, name)
        // 规范化路径必须仍指向该目录下的同名文件，以拒绝符号链接。
        if (file.canonicalFile != File(canonicalDirectory, name)) return null
        return file
    }
}
