package com.crow.mangax.tools.download

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Offline downloads live in filesDir, not in directories cleared as application cache. */
internal object DownloadStorage {
    private val readyRoots = mutableSetOf<String>()

    /**
     * Import both historical cache locations before exposing the persistent root.
     * A failed import leaves its source intact and is retried by the next call.
     */
    @Synchronized
    fun root(
        context: Context,
        name: String,
    ): File {
        require(name == "comic_download" || name == "novel_download")
        val target = File(File(context.filesDir, "downloads"), name)
        val key = target.absolutePath
        if (key in readyRoots && target.isDirectory) return target
        readyRoots.remove(key)
        ensureDirectory(target)
        val sources =
            listOfNotNull(
                context.externalCacheDir?.let { "external" to File(it, name) },
                "internal" to File(File(context.filesDir, "cache"), name),
            ).distinctBy { it.second.absolutePath }
        sources.forEach { (location, source) ->
            val marker = File(target.parentFile, ".$name.legacy-$location.migrated")
            if (!marker.isFile && source.exists()) {
                merge(source, target)
                // Publish only after all files are copied; interrupted imports can repeat.
                val pendingMarker = File(marker.parentFile, "${marker.name}.tmp")
                FileOutputStream(pendingMarker).use { output ->
                    output.write(1)
                    output.fd.sync()
                }
                if (!pendingMarker.renameTo(marker)) throw IOException("Cannot commit download migration")
            }
            // A committed marker prevents deleted downloads being imported again.
            // Cleanup is best-effort; failure does not affect the persistent copy.
            if (marker.isFile) runCatching { source.deleteRecursively() }
        }
        readyRoots.add(key)
        return target
    }

    private fun ensureDirectory(directory: File) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Cannot create download directory: ${directory.name}")
        }
    }

    private fun merge(
        source: File,
        target: File,
    ) {
        if (source.isDirectory) {
            ensureDirectory(target)
            val children = source.listFiles() ?: throw IOException("Cannot list legacy downloads")
            children.forEach { merge(it, File(target, it.name)) }
            return
        }
        if (!source.isFile) throw IOException("Legacy download is not a regular file")
        // A previous interrupted import or newer persistent download takes precedence.
        if (target.isFile && target.length() > 0L) return
        if (target.exists() && !target.isFile) throw IOException("Download path conflicts with directory")
        val temporary = File.createTempFile(".migration-", ".tmp", target.parentFile)
        try {
            source.inputStream().use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            if (temporary.length() != source.length()) throw IOException("Legacy download changed during migration")
            if (!temporary.renameTo(target)) throw IOException("Cannot publish migrated download")
        } finally {
            temporary.delete()
        }
    }

    /** 递归统计目录或文件占用的本地磁盘字节数，异常或缺失时安全返回 0。 */
    fun directoryBytes(file: File): Long =
        runCatching {
            if (!file.exists()) return 0L
            if (file.isFile) return file.length().coerceAtLeast(0L)
            file.listFiles()?.sumOf { child -> directoryBytes(child) } ?: 0L
        }.getOrDefault(0L)
}
