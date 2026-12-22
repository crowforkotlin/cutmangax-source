package com.crow.module_book.ui.helper

import android.content.Context
import android.net.Uri
import java.io.File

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
    private const val NAME = "background.img"

    private fun file(context: Context): File = File(File(context.filesDir, DIR).apply { mkdirs() }, NAME)

    /**
     * 把选中的图片复制进来，返回新路径；失败返回 null（调用方保持原值）。
     *
     * 先写临时文件再改名：中途失败不会把已有的背景图覆盖成半张。
     */
    fun import(
        context: Context,
        uri: Uri,
    ): String? =
        runCatching {
            val target = file(context)
            val part = File(target.parentFile, "$NAME.part")
            context.contentResolver.openInputStream(uri)?.use { input ->
                part.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (!part.renameTo(target)) {
                part.delete()
                return null
            }
            target.absolutePath
        }.getOrNull()

    /** 当前背景图文件；不存在返回 null。 */
    fun current(context: Context): File? = file(context).takeIf { it.length() > 0L }

    fun clear(context: Context) {
        file(context).delete()
    }
}
