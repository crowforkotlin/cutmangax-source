package com.crow.module_main.backup

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 备份目标必须保持单一文件名，避免 URL 解析改变实际写入位置。 */
internal object WebDavTargets {
    fun directory(rawUrl: String): HttpUrl? {
        if (rawUrl.any { it.isISOControl() || it == '\\' }) return null
        val value = rawUrl.trim()
        if (!value.startsWith("https://", ignoreCase = true)) return null
        val authority =
            value
                .substringAfter("://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
        if (authority.isEmpty() || '@' in authority) return null
        val path = value.substringAfter("://").substringAfter('/', "")
        // 解析器允许残缺转义，先检查原始路径中的百分号。
        var index = 0
        while (index < path.length) {
            if (path[index] == '%') {
                if (index + 2 >= path.length || !path[index + 1].isUrlHex() || !path[index + 2].isUrlHex()) {
                    return null
                }
                index += 3
            } else {
                index++
            }
        }
        // 解析器会消除点路径段，必须在解析前拒绝明文与转义形式。
        if (path.split('/').any { it.replace("%2e", ".", ignoreCase = true) in listOf(".", "..") }) return null
        val url = value.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null) {
            return null
        }
        // 单次解码后仍须是普通目录段，避免服务端将分隔符解释为层级。
        if (url.pathSegments.any { segment -> segment.any { it == '/' || it == '\\' || it.isISOControl() || it == '\uFFFD' } }) {
            return null
        }
        return if (url.encodedPath.endsWith("/")) url else url.newBuilder().addPathSegment("").build()
    }

    private fun Char.isUrlHex(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    fun fileName(
        rawName: String,
        allowAutomatic: Boolean,
    ): String? {
        if (rawName.any { it.isISOControl() }) return null
        val name = rawName.ifBlank { WebDavConfig.DEFAULT_REMOTE_FILE }
        if (name != name.trim() || name == "." || name == ".." || name.any { it in "%?#/\\" }) return null
        if (!allowAutomatic && name.equals(AUTO_BACKUP_CLOUD_REMOTE_FILE, ignoreCase = true)) return null
        return name
    }

    fun file(
        directory: HttpUrl,
        name: String,
    ): HttpUrl = directory.newBuilder().addPathSegment(name).build()
}
