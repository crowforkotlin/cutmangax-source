package com.crow.module_main.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.crow.base.tools.extensions.ensureDir
import java.io.File

/**
 * 更新包在内部存储里的落点，以及"这个包到底能不能装"的判断。
 *
 * 放在 `filesDir` 而不是 `externalCacheDir`：外置缓存会被系统按空间压力清掉，
 * 下载途中随时可能失去半个包，只能从头再来。内部存储只有卸载应用才会清空。
 *
 * 文件名带 versionCode：系统安装器会在选中文件后按需读取它，如果下一个版本的
 * 下载复用同一个文件名，转正时的删除/覆盖会把正在安装的那个包抽走。按版本分文件
 * 后，新下载永远不会动到用户正在安装的那一份。
 */
class UpdateStore(context: Context) {

    private companion object {
        /** 跨实例的锁：worker 与界面各自 new 一个 UpdateStore，实例锁拦不住彼此。 */
        val LOCK = Any()
        const val APK_PREFIX = "update-"
    }

    private val mContext: Context = context.applicationContext

    private val mDir: File = File(mContext.filesDir, "update").ensureDir()

    /** 下载完成、校验通过后才会出现在这个路径上。 */
    fun apkFile(versionCode: Int): File = File(mDir, "$APK_PREFIX$versionCode.apk")

    /** 未完成的下载，长度即断点位置。 */
    fun partFile(versionCode: Int): File = File(mDir, "$APK_PREFIX$versionCode.apk.part")

    /**
     * 取指定版本的落盘安装包。
     *
     * 不用旁挂的"元信息文件"记录长度与版本：那个文件自己会写一半、也会与实际长度不符。
     * 直接读 APK 的清单，包名与 versionCode 都对得上才算可用，否则删掉重下。
     *
     * @return 可安装的文件；没有、已损坏或版本不符时返回 null。
     */
    fun readyApk(versionCode: Int): File? {
        if (versionCode <= 0) return null
        val file = apkFile(versionCode)
        synchronized(LOCK) {
            if (!file.isFile) return null
            if (isInstallable(file, versionCode)) return file
            file.delete()
            return null
        }
    }

    /**
     * 把下完的临时文件转正，并清掉其它版本的残留。
     *
     * @return 校验通过并已转正时返回文件；否则删掉临时文件并返回 null。
     */
    fun promote(versionCode: Int): File? {
        if (versionCode <= 0) return null
        val part = partFile(versionCode)
        val apk = apkFile(versionCode)
        synchronized(LOCK) {
            if (!part.isFile) return null
            if (!isInstallable(part, versionCode)) {
                part.delete()
                return null
            }
            // 只删"这个版本"上一次留下的坏包，其它版本的文件可能正被安装器读取。
            apk.delete()
            if (!part.renameTo(apk)) {
                part.delete()
                return null
            }
            prune(except = versionCode)
            return apk
        }
    }

    /** 清掉除 [except] 之外的所有残留：旧版本的包没有保留价值，只会白占几十 MB。 */
    private fun prune(except: Int) {
        val keep = "$APK_PREFIX$except."
        mDir.listFiles()?.forEach { file ->
            if (!file.name.startsWith(APK_PREFIX)) return@forEach
            if (file.name.startsWith(keep)) return@forEach
            file.delete()
        }
    }

    /**
     * 包名与 versionCode 都对得上才算可用。
     *
     * 只比对 versionCode 不够：断点续传时服务器若换了文件，长度可能刚好对上，
     * 但装出来是别的版本甚至别的应用。包名比对把这层挡住。
     */
    private fun isInstallable(file: File, versionCode: Int): Boolean {
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mContext.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                mContext.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
        }.getOrNull() ?: return false
        if (info.packageName != mContext.packageName) return false
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return archiveVersionCode == versionCode.toLong()
    }
}
