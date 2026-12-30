package com.crow.module_book.ui.helper

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.io.OutputStream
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
    private const val MAX_KEEP_IMAGES = 6
    private const val COPY_BUFFER_SIZE = 8 * 1024
    private const val MAX_IMAGE_SIDE = 8192
    private const val MAX_IMAGE_PIXELS = 4096L * 4096L

    /** 与备份读写保持一致的单图上限：8 MiB，导入、恢复和读取都按此限制。 */
    internal const val MAX_IMAGE_BYTES = 8L * 1024L * 1024L
    private val UUID_NAME = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

    private data class ManagedImage(
        val file: File,
        val canonical: File,
        val lastModified: Long,
    )

    private fun dir(context: Context): File = File(context.filesDir, DIR)

    private fun isManagedName(name: String): Boolean = name == LEGACY_NAME || UUID_NAME.matches(name)

    /**
     * 目录本身必须是真实目录而不是符号链接，避免私有目录被替换后把外部文件当成图库。
     * 只校验最后一级目录名，允许系统临时目录或应用数据目录上层存在符号链接。
     */
    private fun isPrivateDirectory(directory: File): Boolean {
        if (!directory.isDirectory) return false
        return runCatching {
            val parentCanonical = directory.parentFile?.canonicalFile
            parentCanonical != null && directory.canonicalFile == File(parentCanonical, directory.name)
        }.getOrDefault(false)
    }

    private fun privateDirectory(dir: File): File? {
        val directory = dir.absoluteFile
        return if (isPrivateDirectory(directory)) directory else null
    }

    private fun ensureDir(dir: File): File? {
        val directory = dir.absoluteFile
        if (!directory.exists() && !directory.mkdirs() && !directory.exists()) return null
        return if (isPrivateDirectory(directory)) directory else null
    }

    /**
     * 只接受私有目录下的本类命名直接子文件。
     * canonicalFile 会解析符号链接，因此符号链接、指向外部目录的路径和嵌套路径都会被拒绝。
     */
    private fun resolveOwnedFile(
        dir: File,
        path: String?,
    ): File? {
        if (path.isNullOrBlank()) return null
        return runCatching<File?> {
            val dirCanonical = dir.canonicalFile
            val raw = File(path)
            val name = raw.name
            if (!isManagedName(name)) return@runCatching null
            val parentCanonical = raw.parentFile?.canonicalFile ?: return@runCatching null
            if (parentCanonical != dirCanonical) return@runCatching null
            val resolved = raw.canonicalFile
            if (resolved != File(dirCanonical, name) || !resolved.isFile) return@runCatching null
            resolved
        }.getOrNull()
    }

    internal fun isSupportedImageSize(
        width: Int,
        height: Int,
    ): Boolean {
        if (width <= 0 || height <= 0) return false
        if (width > MAX_IMAGE_SIDE || height > MAX_IMAGE_SIDE) return false
        return width.toLong() * height.toLong() <= MAX_IMAGE_PIXELS
    }

    /**
     * 用 inJustDecodeBounds 只读图片头部的真实宽高，不分配像素内存；
     * 宽高非法或像素总量过大的图片会被拒绝，避免后续解码占用过高内存。
     */
    private fun isValidImage(file: File): Boolean {
        val length = runCatching { file.length() }.getOrDefault(0L)
        if (length <= 0L || length > MAX_IMAGE_BYTES) return false
        return runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            isSupportedImageSize(options.outWidth, options.outHeight)
        }.getOrDefault(false)
    }

    private fun isReadableImage(
        file: File,
        accept: (File) -> Boolean,
    ): Boolean {
        val length = runCatching { file.length() }.getOrDefault(0L)
        if (length <= 0L || length > MAX_IMAGE_BYTES) return false
        return runCatching { accept(file) }.getOrDefault(false)
    }

    private fun validateSafely(
        validate: (File) -> Boolean,
        file: File,
    ): Boolean = runCatching { validate(file) }.getOrDefault(false)

    /**
     * 有界复制：超过 maxBytes 立即失败，避免把任意大的输入写进私有目录。
     * 返回 false 时调用方负责删除临时文件。
     */
    internal fun copyLimited(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long,
    ): Boolean {
        if (maxBytes <= 0L) return false
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            total += count
            if (total > maxBytes) return false
            output.write(buffer, 0, count)
        }
        return total > 0L
    }

    /**
     * 导入和备份恢复共用的临时文件逻辑：
     * 每次使用新的 UUID 文件名，先写 `.part` 并校验真实图片尺寸，成功后再改名发布。
     * 中途失败只删除本次临时文件和新目标，不会触碰已有背景文件。
     */
    private fun publish(
        directory: File,
        validate: (File) -> Boolean,
        write: (OutputStream) -> Boolean,
    ): String? {
        val target = File(directory, UUID.randomUUID().toString())
        val part = File(directory, "${target.name}.part")
        return try {
            val written = part.outputStream().use { output -> write(output) }
            if (!written || !validateSafely(validate, part)) {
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
    }

    internal fun importStreamToDir(
        dir: File,
        input: InputStream,
        validate: (File) -> Boolean,
    ): String? =
        runCatching<String?> {
            val directory = ensureDir(dir) ?: return@runCatching null
            publish(directory, validate) { output -> copyLimited(input, output, MAX_IMAGE_BYTES) }
        }.getOrNull()

    internal fun importBytesToDir(
        dir: File,
        bytes: ByteArray,
        validate: (File) -> Boolean,
    ): String? =
        runCatching<String?> {
            if (bytes.isEmpty() || bytes.size.toLong() > MAX_IMAGE_BYTES) return@runCatching null
            val directory = ensureDir(dir) ?: return@runCatching null
            publish(directory, validate) { output ->
                output.write(bytes)
                true
            }
        }.getOrNull()

    /**
     * 把选中的图片复制进来，返回新路径；失败返回 null（调用方保持原值）。
     *
     * 每次导入使用新的 UUID 文件名，先写临时文件并校验图片边界，再改名发布：
     * 中途失败不会覆盖已有背景，也不会让图片加载复用旧路径的缓存。
     * 这里不清理旧图，只有上层发布新路径并调用 activate 后才裁剪历史。
     */
    fun import(
        context: Context,
        uri: Uri,
    ): String? =
        runCatching<String?> {
            val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
            input.use { stream ->
                importStreamToDir(dir(context), stream) { file -> isValidImage(file) }
            }
        }.getOrNull()

    /** 备份用：只读取本类私有目录下的背景图，路径不合法、文件缺失或超过上限都返回 null。 */
    fun readBytes(
        context: Context,
        path: String?,
        maxBytes: Long,
    ): ByteArray? = readBytesFrom(dir(context), path, maxBytes)

    internal fun readBytesFrom(
        dir: File,
        path: String?,
        maxBytes: Long,
    ): ByteArray? {
        if (path.isNullOrBlank() || maxBytes <= 0L) return null
        return runCatching<ByteArray?> {
            val directory = privateDirectory(dir) ?: return@runCatching null
            val file = resolveOwnedFile(directory, path) ?: return@runCatching null
            val limit = minOf(maxBytes, MAX_IMAGE_BYTES)
            val length = file.length()
            if (length <= 0L || length > limit) return@runCatching null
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
        runCatching<String?> {
            importBytesToDir(dir(context), bytes) { file -> isValidImage(file) }
        }.getOrNull()

    private fun scanImages(
        directory: File,
        accept: (File) -> Boolean,
    ): List<ManagedImage> {
        val children = runCatching { directory.listFiles() }.getOrNull() ?: return emptyList()
        return children.mapNotNull { child ->
            val canonical = resolveOwnedFile(directory, child.absolutePath) ?: return@mapNotNull null
            if (!isReadableImage(canonical, accept)) return@mapNotNull null
            ManagedImage(File(directory, canonical.name), canonical, canonical.lastModified())
        }
    }

    /**
     * 排序规则：当前图固定在最前，其余按最近修改时间倒序，时间相同用文件名保证结果稳定。
     * 当前图即使很旧也优先展示，满足图库上限时仍要保留当前图。
     */
    private fun orderImages(
        images: List<ManagedImage>,
        activeCanonical: File?,
    ): List<ManagedImage> {
        val comparator =
            compareByDescending<ManagedImage> { image -> image.lastModified }
                .thenBy { image -> image.canonical.name }
        val sorted = images.sortedWith(comparator)
        if (activeCanonical == null) return sorted
        val active = sorted.firstOrNull { image -> image.canonical == activeCanonical } ?: return sorted
        return listOf(active) + sorted.filterNot { image -> image.canonical == activeCanonical }
    }

    /**
     * 图库只读查询：返回最多 6 张合法图片的绝对路径。
     * 不创建目录、不修改时间、不删除文件；空文件、损坏图片、符号链接、part、
     * 非本类命名文件和目录外路径都会被排除。
     */
    internal fun recentFiles(
        dir: File,
        activePath: String?,
        accept: (File) -> Boolean,
    ): List<String> {
        val directory = privateDirectory(dir) ?: return emptyList()
        val images = scanImages(directory, accept)
        if (images.isEmpty()) return emptyList()
        val activeCanonical =
            resolveOwnedFile(directory, activePath)
                ?.takeIf { candidate -> images.any { image -> image.canonical == candidate } }
        return orderImages(images, activeCanonical)
            .take(MAX_KEEP_IMAGES)
            .map { image -> image.file.absolutePath }
    }

    fun recent(
        context: Context,
        activePath: String,
    ): List<String> = recentFiles(dir(context), activePath) { file -> isValidImage(file) }

    private fun deleteOwnedFile(
        directory: File,
        file: File,
    ): Boolean {
        val resolved = resolveOwnedFile(directory, file.absolutePath) ?: return false
        return runCatching { resolved.delete() }.getOrDefault(false)
    }

    /**
     * 发布新背景后调用：更新当前文件的上次使用时间，并把超过 6 张的最旧 managed 文件清掉。
     * 当前图始终保留；path 为空时只裁剪历史，不把任何旧图重新设为当前图。
     * 仅接受本类私有目录下的合法图片，外部路径、符号链接和损坏文件不会被动到。
     */
    internal fun activateFiles(
        dir: File,
        path: String?,
        now: Long,
        accept: (File) -> Boolean,
    ): List<String> {
        val directory = privateDirectory(dir) ?: return emptyList()
        val target =
            resolveOwnedFile(directory, path)
                ?.takeIf { file -> isReadableImage(file, accept) }
        if (target != null) {
            runCatching { target.setLastModified(now) }
        }
        val images = scanImages(directory, accept)
        val activeCanonical =
            target
                ?.takeIf { candidate -> images.any { image -> image.canonical == candidate } }
        val ordered = orderImages(images, activeCanonical)
        val kept = ordered.take(MAX_KEEP_IMAGES)
        ordered.drop(MAX_KEEP_IMAGES).forEach { image ->
            if (image.canonical != activeCanonical) {
                deleteOwnedFile(directory, image.file)
            }
        }
        return kept.map { image -> image.file.absolutePath }
    }

    fun activate(
        context: Context,
        path: String,
    ): List<String> = activateFiles(dir(context), path, System.currentTimeMillis()) { file -> isValidImage(file) }

    internal fun clearFile(
        dir: File,
        path: String?,
    ): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val directory = privateDirectory(dir) ?: return@runCatching false
            deleteOwnedFile(directory, File(path))
        }.getOrDefault(false)
    }

    /**
     * 清理不再使用的背景图文件。
     *
     * 只允许删除私有 novel_bg 目录下本类生成的 UUID 文件名或旧版 background.img，
     * 持久化设置里的任意路径一律忽略；符号链接、目录和非直接子文件同样拒绝。
     * 这里只做单文件安全删除，不承担图库裁剪，避免调用方未发布新图时提前删旧图。
     */
    fun clear(
        context: Context,
        path: String?,
    ) {
        if (path.isNullOrBlank()) return
        clearFile(dir(context), path)
    }
}
